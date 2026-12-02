package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import com.vecv.snop.api.dto.AsmDtos.LineFilters;
import com.vecv.snop.api.dto.AsmDtos.LinesResponse;
import com.vecv.snop.api.dto.AsmDtos.OverrideRequest;
import com.vecv.snop.api.dto.AsmDtos.PeriodValue;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.api.error.StaleAsmWriteException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.FactPlanning;
import com.vecv.snop.domain.PlanningCombination;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.enums.CombinationStatus;
import com.vecv.snop.repository.AuditLogStateStore;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.FactPlanningRepository;
import com.vecv.snop.repository.PlanningCombinationRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.stream.Collectors;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.oauth2.jwt.Jwt;

@Service
public class AsmModerationService {

    public static final String MEASURE_DEALER_INDENT = "DomDealerIndent";
    public static final String MEASURE_CSM_INDENT = "DomCsmIndent";
    private static final List<String> CONTRACT_PERIODS = List.of("W1", "W2", "W3", "W4", "AUG", "SEP");
    private static final ObjectMapper ATTRIBUTE_JSON = new ObjectMapper();

    private final CsmCycleContextService contexts;
    private final DimensionMemberRepository dimensionMembers;
    private final PlanningCombinationRepository combinations;
    private final FactPlanningRepository facts;
    private final AuditLogStateStore lineStates;
    private final IndentReadService indentRead;

    @Value("${app.asm.tolerance-pct:10}")
    private int tolerancePct = 10;

    public AsmModerationService(CsmCycleContextService contexts,
                                DimensionMemberRepository dimensionMembers,
                                PlanningCombinationRepository combinations,
                                FactPlanningRepository facts,
                                AuditLogStateStore lineStates,
                                IndentReadService indentRead) {
        this.contexts = contexts;
        this.dimensionMembers = dimensionMembers;
        this.combinations = combinations;
        this.facts = facts;
        this.lineStates = lineStates;
        this.indentRead = indentRead;
    }

    @Transactional(readOnly = true)
    public LinesResponse listLines(Jwt jwt, String cycleId, String search, int page, int pageSize) {
        return listLines(jwt, cycleId, search, null, page, pageSize);
    }

    @Transactional(readOnly = true)
    public LinesResponse listLines(Jwt jwt, String cycleId, String search, LineFilters filters, int page, int pageSize) {
        AsmCycleContext context = contexts.resolve(jwt, cycleId);
        if (page < 1 || pageSize < 1 || pageSize > 500) {
            throw com.vecv.snop.api.error.ApiException.badRequest("ERR_PAGE_INVALID", "Page must be positive and pageSize must be between 1 and 500.");
        }
        validateFilters(filters);

        Map<String, DimensionMember> products = new HashMap<>();
        for (DimensionMember dealer : context.dealers()) {
            if (!context.clusterId().equals(dealer.getParent()) || !"DEALER".equals(dealer.getLevel())) {
                continue;
            }
            for (PlanningCombination combination : combinations.findByDim2Member(dealer.getMemberId())) {
                if (combination.getStatus() != CombinationStatus.ACTIVE) {
                    continue;
                }
                dimensionMembers.findByMemberId(combination.getDim1Member())
                        .filter(product -> "FERT".equals(product.getLevel()))
                        .filter(product -> !Boolean.FALSE.equals(product.getIsActive()))
                        .filter(product -> context.verticalId().equals(product.getParent()))
                        .ifPresent(product -> products.putIfAbsent(product.getMemberId(), product));
            }
        }

        Set<String> dealerIds = context.submittedDealerIds().stream().collect(Collectors.toSet());
        Set<String> fertIds = products.keySet();
        Map<CellKey, BigDecimal> submitted = new HashMap<>();
        Map<String, Map<String, BigDecimal>> submittedByDealer = new HashMap<>();
        Set<String> productsWithDealerEntries = new HashSet<>();
        for (FactPlanning fact : facts.findByWorkflowRunAndMeasure(cycleId, MEASURE_DEALER_INDENT)) {
            if (dealerIds.contains(fact.getDim2Member()) && fertIds.contains(fact.getDim1Member())) {
            productsWithDealerEntries.add(fact.getDim1Member());
                submitted.merge(new CellKey(fact.getDim1Member(), fact.getPeriod()), valueOf(fact), BigDecimal::add);
                submittedByDealer.computeIfAbsent(fact.getDim1Member(), ignored -> new HashMap<>())
                        .merge(fact.getDim2Member(), valueOf(fact), BigDecimal::add);
            }
        }

        Map<CellKey, BigDecimal> overrides = new HashMap<>();
        for (FactPlanning fact : facts.findByWorkflowRunAndMeasure(cycleId, MEASURE_CSM_INDENT)) {
            if (context.clusterId().equals(fact.getDim2Member()) && fertIds.contains(fact.getDim1Member())) {
                overrides.put(new CellKey(fact.getDim1Member(), fact.getPeriod()), valueOf(fact));
            }
        }
        Map<String, AuditLogStateStore.State> states = lineStates.findLatestByFert(
            cycleId, context.clusterId(), context.verticalId(), products.keySet());

        List<AsmLine> assembled = new ArrayList<>();
        Set<String> selectedDealerIds = selectedDealerIds(context.dealers(), filters, context.clusterId());
        Set<String> clusterDealerIds = context.dealers().stream()
            .filter(dealer -> "DEALER".equals(dealer.getLevel()) && context.clusterId().equals(dealer.getParent()))
            .map(DimensionMember::getMemberId)
            .collect(Collectors.toSet());
        Map<String, IndentReadService.StockAgeTotals> stockAging = filters != null && needsStock(filters.status())
            ? indentRead.stockAgingByProduct(clusterDealerIds, fertIds)
            : Map.of();
        for (DimensionMember product : products.values()) {
            AsmLine line = line(product, context.buckets(), submitted, overrides, states.get(product.getMemberId()));
            if (!matchesFilters(product, search, filters, selectedDealerIds, submittedByDealer,
                productsWithDealerEntries, stockAging, line)) {
                continue;
            }
            assembled.add(line);
        }
        assembled.sort(Comparator.comparing(AsmLine::fertCode));
        int from = Math.min((page - 1) * pageSize, assembled.size());
        int to = Math.min(from + pageSize, assembled.size());
        return new LinesResponse(cycleId, context.clusterId(), context.vertical().getCode(),
                context.task().getStatus().name(), context.closesAt(), context.writable(), page, pageSize,
                assembled.size(), List.copyOf(assembled.subList(from, to)));
    }

    @Transactional
    public AsmLine updateOverride(Jwt jwt, String cycleId, String fertCode, String ifMatch,
                                  OverrideRequest request) {
        AsmCycleContext context = contexts.resolveForWrite(jwt, cycleId);
        contexts.requireWritable(context);
        AsmLine current = listLines(jwt, cycleId, fertCode, 1, 500).lines().stream()
                .filter(line -> line.fertCode().equals(fertCode))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("ERR_FERT_NOT_FOUND",
                        "FERT " + fertCode + " is not in the assigned cluster and vertical."));
        AuditLogStateStore.State state = lineStates.findLatestByFert(
            cycleId, context.clusterId(), context.verticalId(), List.of(fertCode)).get(fertCode);
        long actualVersion = state == null ? 0 : state.version();
        long expectedVersion = parseVersion(ifMatch);
        if (expectedVersion != actualVersion) {
            throw new StaleAsmWriteException(current);
        }
        if ((request.values() == null || request.values().isEmpty()) && request.reason() == null) {
            throw ApiException.badRequest("ERR_EMPTY_UPDATE", "Provide at least one period value or a reason update.");
        }
        if (request.values() != null) {
            for (Map.Entry<String, Integer> entry : request.values().entrySet()) {
                int index = CONTRACT_PERIODS.indexOf(entry.getKey());
                if (index < 0 || index >= context.buckets().size()) {
                    throw ApiException.badRequest("ERR_PERIOD_INVALID", "Unknown period " + entry.getKey() + ".");
                }
                Integer requestedValue = entry.getValue();
                if (requestedValue != null && requestedValue < 0) {
                    throw ApiException.badRequest("ERR_INVALID_QUANTITY", "Quantities must be non-negative integers.");
                }
            }
        }

        String reason = updatedReason(request.reason(), state == null ? null : state.reason());
        BigDecimal newGrand = current.currentGrand();
        if (request.values() != null) {
            for (Map.Entry<String, Integer> entry : request.values().entrySet()) {
            TimeBucket bucket = context.buckets().get(CONTRACT_PERIODS.indexOf(entry.getKey()));
            PeriodValue period = current.periods().stream()
                .filter(value -> value.sourcePeriod().equals(bucket.getPeriod()))
                .findFirst().orElseThrow();
            BigDecimal target = entry.getValue() == null
                ? period.submitted() : BigDecimal.valueOf(entry.getValue());
            newGrand = newGrand.subtract(period.current()).add(target);
            }
        }
        String operation = request.values() == null || request.values().isEmpty() ? "REASON"
            : request.values().values().stream().allMatch(java.util.Objects::isNull) ? "CLEAR" : "OVERRIDE";
        lineStates.append(cycleId, context.clusterId(), context.verticalId(), fertCode,
            jwt.getSubject(), context.run().getTenant(), operation, current.currentGrand(), newGrand, reason);

        if (request.values() != null) {
            for (Map.Entry<String, Integer> entry : request.values().entrySet()) {
                int index = CONTRACT_PERIODS.indexOf(entry.getKey());
                Integer requestedValue = entry.getValue();
                TimeBucket bucket = context.buckets().get(index);
                BigDecimal submittedValue = current.periods().stream()
                        .filter(period -> period.sourcePeriod().equals(bucket.getPeriod()))
                        .map(PeriodValue::submitted)
                        .findFirst().orElse(BigDecimal.ZERO);
                FactPlanning fact = facts
                        .findByWorkflowRunAndMeasureAndPeriodAndDim1MemberAndDim2Member(
                                cycleId, MEASURE_CSM_INDENT, bucket.getPeriod(), fertCode, context.clusterId())
                        .orElse(null);
                if (requestedValue == null || BigDecimal.valueOf(requestedValue).compareTo(submittedValue) == 0) {
                    if (fact != null) {
                        facts.delete(fact);
                    }
                } else {
                    if (fact == null) {
                        fact = new FactPlanning();
                        fact.setFactId("CSM-" + UUID.randomUUID());
                        fact.setTenant(context.run().getTenant());
                        fact.setWorkflowRun(cycleId);
                        fact.setScenario(context.run().getScenario());
                        fact.setMeasure(MEASURE_CSM_INDENT);
                        fact.setPeriod(bucket.getPeriod());
                        fact.setDim1Member(fertCode);
                        fact.setDim2Member(context.clusterId());
                    }
                    fact.setValue(BigDecimal.valueOf(requestedValue));
                    fact.setUpdatedAt(java.time.Instant.now());
                    facts.saveAndFlush(fact);
                }
            }
        }
        return listLines(jwt, cycleId, fertCode, 1, 500).lines().stream()
                .filter(line -> line.fertCode().equals(fertCode))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("ERR_FERT_NOT_FOUND", "FERT " + fertCode + " was not found."));
    }

    @Transactional
    public AsmLine clearOverride(Jwt jwt, String cycleId, String fertCode, String ifMatch) {
        Map<String, Integer> values = new java.util.LinkedHashMap<>();
        for (String period : CONTRACT_PERIODS) {
            values.put(period, null);
        }
        return updateOverride(jwt, cycleId, fertCode, ifMatch,
                new OverrideRequest(values, com.fasterxml.jackson.databind.node.NullNode.getInstance()));
    }

    private static String updatedReason(JsonNode reason, String currentReason) {
        if (reason == null) {
            return currentReason;
        }
        if (reason.isNull()) {
            return null;
        }
        if (!reason.isTextual()) {
            throw ApiException.badRequest("ERR_REASON_INVALID", "Reason must be a string or null.");
        }
        String text = reason.asText();
        if (text.length() > 500) {
            throw ApiException.unprocessable("ERR_REASON_TOO_LONG", "Reason must be 500 characters or fewer.");
        }
        return text.isBlank() ? null : text;
    }

    private static long parseVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw ApiException.preconditionRequired("ERR_IF_MATCH_REQUIRED", "Send the line ETag in If-Match.");
        }
        String tag = ifMatch.trim();
        if (tag.length() >= 2 && tag.startsWith("\"") && tag.endsWith("\"")) {
            tag = tag.substring(1, tag.length() - 1);
        }
        if (!tag.matches("v\\d+")) {
            throw ApiException.badRequest("ERR_IF_MATCH_INVALID", "If-Match must contain an ETag such as \\\"v1\\\".");
        }
        try {
            return Long.parseLong(tag.substring(1));
        } catch (NumberFormatException exception) {
            throw ApiException.badRequest("ERR_IF_MATCH_INVALID", "If-Match contains an invalid version.");
        }
    }

    private AsmLine line(DimensionMember product, List<TimeBucket> buckets,
                         Map<CellKey, BigDecimal> submitted, Map<CellKey, BigDecimal> overrides,
                         AuditLogStateStore.State state) {
        List<PeriodValue> periods = new ArrayList<>();
        BigDecimal submittedGrand = BigDecimal.ZERO;
        BigDecimal currentGrand = BigDecimal.ZERO;
        boolean overridden = false;
        for (int index = 0; index < buckets.size(); index++) {
            TimeBucket bucket = buckets.get(index);
            String alias = periodAlias(bucket, index);
            CellKey key = new CellKey(product.getMemberId(), bucket.getPeriod());
            BigDecimal submittedValue = submitted.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal override = overrides.get(key);
            boolean hasOverride = override != null && override.compareTo(submittedValue) != 0;
            BigDecimal currentValue = hasOverride ? override : submittedValue;
            periods.add(new PeriodValue(alias, bucket.getPeriod(), submittedValue, currentValue, hasOverride));
            submittedGrand = submittedGrand.add(submittedValue);
            currentGrand = currentGrand.add(currentValue);
            overridden |= hasOverride;
        }
        String reason = state == null ? null : state.reason();
        boolean reasonRequired = requiresReason(submittedGrand, currentGrand, reason);
        return new AsmLine(product.getMemberId(), product.getName(), List.copyOf(periods),
                submittedGrand, currentGrand, overridden, reason,
                state == null ? 0 : state.version(),
                reasonRequired, overridden && reasonRequired);
    }

    private boolean requiresReason(BigDecimal submitted, BigDecimal current, String reason) {
        if (reason != null && !reason.isBlank()) {
            return false;
        }
        BigDecimal deviation = current.subtract(submitted).abs();
        if (deviation.signum() == 0) {
            return false;
        }
        if (submitted.signum() == 0) {
            return true;
        }
        BigDecimal threshold = submitted.multiply(BigDecimal.valueOf(tolerancePct))
            .divide(BigDecimal.valueOf(100));
        return deviation.compareTo(threshold) > 0;
    }

    private static String periodAlias(TimeBucket bucket, int index) {
        if (bucket.getSequenceNo() != null && bucket.getSequenceNo() >= 1 && bucket.getSequenceNo() <= CONTRACT_PERIODS.size()) {
            return CONTRACT_PERIODS.get(bucket.getSequenceNo() - 1);
        }
        return index < CONTRACT_PERIODS.size() ? CONTRACT_PERIODS.get(index) : bucket.getPeriod();
    }

    private static BigDecimal valueOf(FactPlanning fact) {
        return fact.getValue() == null ? BigDecimal.ZERO : fact.getValue();
    }

    private static boolean contains(String value, String search) {
        return value != null && value.toLowerCase(java.util.Locale.ROOT)
                .contains(search.toLowerCase(java.util.Locale.ROOT));
    }

    private boolean matchesFilters(DimensionMember product, String search, LineFilters filters,
                                   Set<String> selectedDealerIds,
                                   Map<String, Map<String, BigDecimal>> submittedByDealer,
                                   Set<String> productsWithDealerEntries,
                                   Map<String, IndentReadService.StockAgeTotals> stockAging,
                                   AsmLine line) {
        if (search != null && !search.isBlank()
                && !contains(product.getMemberId(), search) && !contains(product.getSourceCode(), search)
                && !contains(product.getName(), search) && !contains(product.getCode(), search)) {
            return false;
        }
        if (filters == null) {
            return true;
        }
        if (hasValues(filters.fert()) && !matchesAny(filters.fert(), product.getMemberId(), product.getCode(), product.getSourceCode())) {
            return false;
        }
        if (hasValues(filters.subVertical())
                && !matchesAny(filters.subVertical(), attribute(product, "sub_vertical"))) {
            return false;
        }
        if (hasValues(filters.segment())
                && !matchesAny(filters.segment(), attribute(product, "eicher_segment"), attribute(product, "segment"))) {
            return false;
        }
        if (hasValues(filters.mpg()) || hasValues(filters.tonnage())
                || hasValues(filters.fuel()) || hasValues(filters.cabin())) {
            com.vecv.snop.api.dto.IndentDtos.ProductReference reference = indentRead.toProductReference(product);
            if (hasValues(filters.mpg()) && !matchesAny(filters.mpg(), reference.mpg())) {
                return false;
            }
            if (hasValues(filters.tonnage()) && !matchesAny(filters.tonnage(), reference.tonnage())) {
                return false;
            }
            if (hasValues(filters.fuel()) && !matchesAny(filters.fuel(), reference.fuel())) {
                return false;
            }
            String cabinAlias = "Non-AC".equalsIgnoreCase(reference.acType()) ? "NonAC" : reference.acType();
            if (hasValues(filters.cabin()) && !matchesAny(filters.cabin(), reference.acType(), cabinAlias)) {
                return false;
            }
        }
        if (!hasValues(filters.dealer())) {
            return matchesStatuses(filters.status(), line, productsWithDealerEntries.contains(product.getMemberId()),
                    stockAging.get(product.getMemberId()));
        }
        if (selectedDealerIds.isEmpty()) {
            return false;
        }
        Map<String, BigDecimal> dealerTotals = submittedByDealer.getOrDefault(product.getMemberId(), Map.of());
        boolean matchAll = filters.dealerMatch() == null || filters.dealerMatch().isBlank()
                || "ALL".equalsIgnoreCase(filters.dealerMatch());
        if (!matchAll && !"ANY".equalsIgnoreCase(filters.dealerMatch())) {
            throw ApiException.badRequest("ERR_DEALER_MATCH_INVALID", "dealerMatch must be ALL or ANY.");
        }
        long matchingDealers = selectedDealerIds.stream()
                .filter(dealerId -> dealerTotals.getOrDefault(dealerId, BigDecimal.ZERO).signum() > 0)
                .count();
        return (matchAll ? matchingDealers == selectedDealerIds.size() : matchingDealers > 0)
                && matchesStatuses(filters.status(), line, productsWithDealerEntries.contains(product.getMemberId()),
                        stockAging.get(product.getMemberId()));
    }

    private static boolean needsStock(List<String> statuses) {
        return hasValues(statuses) && statuses.stream().anyMatch(status -> status != null
                && ("aged60".equalsIgnoreCase(status) || "aged90".equalsIgnoreCase(status)
                || "aged180".equalsIgnoreCase(status)));
    }

    private static void validateFilters(LineFilters filters) {
        if (filters == null) {
            return;
        }
        if (filters.dealerMatch() != null && !filters.dealerMatch().isBlank()
                && !"ALL".equalsIgnoreCase(filters.dealerMatch())
                && !"ANY".equalsIgnoreCase(filters.dealerMatch())) {
            throw ApiException.badRequest("ERR_DEALER_MATCH_INVALID", "dealerMatch must be ALL or ANY.");
        }
        if (!allIn(filters.segment(), Set.of("R", "S", "D"))) {
            throw ApiException.badRequest("ERR_SEGMENT_INVALID", "Unsupported segment filter.");
        }
        if (!allIn(filters.cabin(), Set.of("AC", "NONAC"))) {
            throw ApiException.badRequest("ERR_CABIN_INVALID", "Unsupported cabin filter.");
        }
        if (!allIn(filters.status(), Set.of("NOENTRY", "EXCEPTION", "AGED60", "AGED90", "AGED180"))) {
            throw ApiException.badRequest("ERR_STATUS_INVALID", "Unsupported status filter.");
        }
    }

    private static boolean allIn(List<String> values, Set<String> allowed) {
        return values == null || values.stream().filter(value -> value != null && !value.isBlank())
                .allMatch(value -> allowed.contains(value.toUpperCase(java.util.Locale.ROOT)));
    }

    private static boolean matchesStatuses(List<String> statuses, AsmLine line, boolean hasDealerEntry,
                                           IndentReadService.StockAgeTotals stock) {
        if (!hasValues(statuses)) {
            return true;
        }
        BigDecimal over60 = stock == null ? BigDecimal.ZERO
                : stock.days60To90().add(stock.days90To180()).add(stock.over180());
        BigDecimal over90 = stock == null ? BigDecimal.ZERO : stock.days90To180().add(stock.over180());
        BigDecimal over180 = stock == null ? BigDecimal.ZERO : stock.over180();
        return statuses.stream().filter(status -> status != null && !status.isBlank())
            .allMatch(status -> switch (status.toLowerCase(java.util.Locale.ROOT)) {
            case "noentry" -> !hasDealerEntry && !line.overridden();
            case "exception" -> line.open();
            case "aged60" -> over60.signum() > 0;
            case "aged90" -> over90.signum() > 0;
            case "aged180" -> over180.signum() > 0;
            default -> throw ApiException.badRequest("ERR_STATUS_INVALID", "Unsupported status filter.");
        });
    }

    private static Set<String> selectedDealerIds(List<DimensionMember> dealers, LineFilters filters, String clusterId) {
        if (filters == null || !hasValues(filters.dealer())) {
            return Set.of();
        }
        return dealers.stream()
                .filter(dealer -> "DEALER".equals(dealer.getLevel()) && clusterId.equals(dealer.getParent()))
                .filter(dealer -> matchesAny(filters.dealer(), dealer.getMemberId(), dealer.getCode(), dealer.getSourceCode()))
                .map(DimensionMember::getMemberId)
                .collect(Collectors.toSet());
    }

    private static boolean hasValues(List<String> values) {
        return values != null && values.stream().anyMatch(value -> value != null && !value.isBlank());
    }

    private static boolean matchesAny(List<String> requested, String... actualValues) {
        return requested.stream().filter(value -> value != null && !value.isBlank())
                .anyMatch(value -> java.util.Arrays.stream(actualValues)
                        .anyMatch(actual -> actual != null && actual.equalsIgnoreCase(value)));
    }

    private static String attribute(DimensionMember product, String key) {
        if (product.getAttributes() == null || product.getAttributes().isBlank()) {
            return null;
        }
        try {
            JsonNode attributes = ATTRIBUTE_JSON.readTree(product.getAttributes());
            JsonNode value = attributes == null ? null : attributes.get(key);
            return value == null || value.isNull() ? null : value.asText();
        } catch (JsonProcessingException ignored) {
            return null;
        }
    }

    private record CellKey(String fertMemberId, String periodId) {
    }
}
