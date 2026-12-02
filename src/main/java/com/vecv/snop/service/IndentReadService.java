package com.vecv.snop.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vecv.snop.api.dto.CycleDtos.CycleTotals;
import com.vecv.snop.api.dto.CycleDtos.DealerCycleSummary;
import com.vecv.snop.api.dto.CycleDtos.MonthTotal;
import com.vecv.snop.api.dto.CycleDtos.Permissions;
import com.vecv.snop.api.dto.IndentDtos.DealerStockBreakdown;
import com.vecv.snop.api.dto.IndentDtos.FertOption;
import com.vecv.snop.api.dto.IndentDtos.FertOptions;
import com.vecv.snop.api.dto.IndentDtos.IndentLine;
import com.vecv.snop.api.dto.IndentDtos.IndentLinePage;
import com.vecv.snop.api.dto.IndentDtos.IndentPeriodCell;
import com.vecv.snop.api.dto.IndentDtos.LivePosBreakdown;
import com.vecv.snop.api.dto.IndentDtos.PipelineBreakdown;
import com.vecv.snop.api.dto.IndentDtos.ProductReference;
import com.vecv.snop.api.dto.IndentDtos.TrendBreakdown;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.FactPlanning;
import com.vecv.snop.domain.PlanningCombination;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.TimePeriod;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.enums.CombinationStatus;
import com.vecv.snop.domain.enums.Grain;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.FactPlanningRepository;
import com.vecv.snop.repository.PlanningCombinationRepository;
import com.vecv.snop.repository.TimeBucketRepository;
import com.vecv.snop.repository.TimePeriodRepository;
import com.vecv.snop.repository.WorkflowRunRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IndentReadService {

    public static final String MEASURE_DEALER_INDENT = "DomDealerIndent";
    public static final String FERT_LEVEL = "FERT";

    private static final String PRODUCT_DIMENSION = "PRODUCT";

    private static final String FINISHED_GOODS = "FinishedGoodsOnHand";
    private static final String STOCK_LT_60 = "StockAgingLt60";
    private static final String STOCK_60_90 = "StockAging60to90";
    private static final String STOCK_90_180 = "StockAging90to180";
    private static final String STOCK_GT_180 = "StockAgingGt180";
    private static final String LIVE_PO = "LivePO";
    private static final String PIPELINE_CONFIRMED = "PipelineConfirmed";
    private static final String PIPELINE_FA = "FinanceAwaited";
    private static final String PIPELINE_FC = "FinanceCleared";
    private static final String PIPELINE_HOT = "HotInquiry";
    private static final String OFFTAKE = "Offtake";
    private static final String RETAIL = "Retail";

    private static final List<String> REFERENCE_MEASURES = List.of(
            FINISHED_GOODS, STOCK_LT_60, STOCK_60_90, STOCK_90_180, STOCK_GT_180, LIVE_PO,
            PIPELINE_CONFIRMED, PIPELINE_FA, PIPELINE_FC, PIPELINE_HOT, OFFTAKE, RETAIL);

    private static final ObjectMapper ATTRIBUTES_JSON = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final CycleContextService contexts;
    private final PlanningCombinationRepository combinations;
    private final DimensionMemberRepository dimensionMembers;
    private final FactPlanningRepository facts;
    private final WorkflowRunRepository workflowRuns;
    private final TimeBucketRepository timeBuckets;
    private final TimePeriodRepository timePeriods;

    public IndentReadService(CycleContextService contexts,
                             PlanningCombinationRepository combinations,
                             DimensionMemberRepository dimensionMembers,
                             FactPlanningRepository facts,
                             WorkflowRunRepository workflowRuns,
                             TimeBucketRepository timeBuckets,
                             TimePeriodRepository timePeriods) {
        this.contexts = contexts;
        this.combinations = combinations;
        this.dimensionMembers = dimensionMembers;
        this.facts = facts;
        this.workflowRuns = workflowRuns;
        this.timeBuckets = timeBuckets;
        this.timePeriods = timePeriods;
    }

    @Transactional(readOnly = true)
    public DealerCycleSummary summary(String dealerId, String cycleId) {
        CycleContext context = contexts.resolve(dealerId, cycleId);
        LoadedCycle loaded = load(context);
        List<PlanningCombination> lines = loaded.lines();
        int blankLines = (int) lines.stream().filter(line -> !loaded.hasEntries(line.getDim1Member())).count();
        return new DealerCycleSummary(
                context.cycleId(),
                cycleLabel(context),
                new com.vecv.snop.api.dto.CycleDtos.DealerReference(
                        codeOf(context.dealer()), context.dealer().getName()),
                statusOf(context),
                context.closesAt(),
                lines.size(),
                totals(loaded),
                new Permissions(context.writable(), context.writable(), context.writable()),
                context.task().getTaskId(),
                versionOf(context.task().getVersion()));
    }

    @Transactional(readOnly = true)
    public IndentLinePage list(String dealerId, String cycleId, String search, boolean includeReference,
                               List<String> collapsedGroups, int page, int size, String sort) {
        CycleContext context = contexts.resolve(dealerId, cycleId);
        LoadedCycle loaded = load(context);
        boolean includePipeline = collapsedGroups == null || !collapsedGroups.contains("pipeline");

        List<IndentLine> assembled = new ArrayList<>();
        for (PlanningCombination combination : loaded.lines()) {
            DimensionMember product = loaded.product(combination.getDim1Member());
            if (!matches(product, search)) {
                continue;
            }
            assembled.add(line(combination, loaded, includeReference, includePipeline));
        }
        assembled.sort(comparator(sort));

        int total = assembled.size();
        int from = Math.min(page * size, total);
        int to = Math.min(from + size, total);
        List<IndentLine> items = List.copyOf(assembled.subList(from, to));
        int totalPages = total == 0 ? 0 : (total + size - 1) / size;
        return new IndentLinePage(page, size, (long) total, totalPages, items);
    }

    @Transactional(readOnly = true)
    public FertOptions fertOptions(String dealerId, String cycleId, String search) {
        CycleContext context = contexts.resolve(dealerId, cycleId);
        Set<String> planned = combinations.findByDim2Member(dealerId).stream()
                .filter(combination -> combination.getStatus() == CombinationStatus.ACTIVE)
                .map(PlanningCombination::getDim1Member)
                .collect(Collectors.toSet());

        List<FertOption> items = new ArrayList<>();
        for (DimensionMember member : dimensionMembers.findByDimensionAndLevel(PRODUCT_DIMENSION, FERT_LEVEL)) {
            if (Boolean.FALSE.equals(member.getIsActive()) || !matches(member, search)) {
                continue;
            }
            items.add(new FertOption(member.getMemberId(), toProductReference(member),
                    !planned.contains(member.getMemberId())));
        }
        items.sort(Comparator.comparing(option -> nullSafe(option.product().fertCode())));
        return new FertOptions(context.cycleId(), context.writable(), (long) items.size(), List.copyOf(items));
    }

    @Transactional(readOnly = true)
    public LoadedCycle loadFor(CycleContext context) {
        return load(context);
    }

    public CycleTotals totals(LoadedCycle loaded) {
        CycleContext context = loaded.context();
        Map<String, BigDecimal> monthTotals = new LinkedHashMap<>();
        Map<String, List<String>> monthWeeks = new LinkedHashMap<>();
        Map<String, String> monthLabels = new LinkedHashMap<>();

        for (TimeBucket bucket : context.buckets()) {
            String periodId = bucket.getPeriod();
            TimePeriod period = context.periods().get(periodId);
            boolean weekly = period != null && period.getGrain() == Grain.PLANNING_WEEK;
            String monthId = weekly ? period.getParentPeriod() : periodId;
            if (monthId == null) {
                monthId = periodId;
            }
            monthLabels.putIfAbsent(monthId, monthLabel(monthId));
            monthTotals.merge(monthId, bucketValue(loaded, periodId), BigDecimal::add);
            if (weekly && period.getSequenceInParent() != null) {
                monthWeeks.computeIfAbsent(monthId, key -> new ArrayList<>())
                        .add("W" + period.getSequenceInParent());
            }
        }

        List<MonthTotal> months = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : monthTotals.entrySet()) {
            String monthId = entry.getKey();
            String label = monthLabels.getOrDefault(monthId, monthId);
            List<String> weeks = monthWeeks.get(monthId);
            if (weeks != null && !weeks.isEmpty()) {
                label = label + " (" + weeks.get(0) + "-" + weeks.get(weeks.size() - 1) + ")";
            }
            months.add(new MonthTotal(monthId, label, entry.getValue()));
        }
        int blankLines = (int) loaded.lines().stream()
                .filter(line -> !loaded.hasEntries(line.getDim1Member())).count();
        return new CycleTotals(months, blankLines);
    }

    public String recipient(CycleContext context) {
        DimensionMember dealer = context.dealer();
        if (dealer.getParent() != null) {
            DimensionMember parent = dimensionMembers.findByMemberId(dealer.getParent()).orElse(null);
            if (parent != null && parent.getName() != null) {
                return parent.getName();
            }
        }
        return dealer.getName();
    }

    public IndentLine line(PlanningCombination combination, LoadedCycle loaded, boolean includeReference,
                           boolean includePipeline) {
        CycleContext context = loaded.context();
        String productMemberId = combination.getDim1Member();
        DimensionMember product = loaded.product(productMemberId);
        ProductReference reference = toProductReference(product);
        String lineId = lineIdFor(product);

        BigDecimal stock = null;
        DealerStockBreakdown stockBreakdown = null;
        BigDecimal livePos = null;
        LivePosBreakdown livePosBreakdown = null;
        PipelineBreakdown pipeline = null;
        BigDecimal offTakeL3 = null;
        TrendBreakdown offTakeTrend = null;
        BigDecimal retailL3 = null;
        TrendBreakdown retailTrend = null;
        BigDecimal lastCycle = null;

        if (includeReference) {
            String basePeriod = context.run().getBasePeriod();
            stockBreakdown = loaded.stockBreakdown(productMemberId, basePeriod);
            BigDecimal stockValue = stockBreakdown != null
                    ? Objects.requireNonNullElse(stockBreakdown.total(), BigDecimal.ZERO)
                    : Objects.requireNonNullElse(loaded.referenceValue(FINISHED_GOODS, productMemberId, basePeriod), BigDecimal.ZERO);
            stock = stockValue;
            BigDecimal opening = Objects.requireNonNullElse(
                    loaded.referenceValue(FINISHED_GOODS, productMemberId, previousMonth(basePeriod)), BigDecimal.ZERO);
            BigDecimal live = Objects.requireNonNullElse(loaded.referenceValue(LIVE_PO, productMemberId, basePeriod), BigDecimal.ZERO);
            livePos = live;
            livePosBreakdown = new LivePosBreakdown(opening, live);
            if (includePipeline) {
                pipeline = new PipelineBreakdown(
                    Objects.requireNonNullElse(loaded.referenceValue(PIPELINE_CONFIRMED, productMemberId, basePeriod), BigDecimal.ZERO),
                    Objects.requireNonNullElse(loaded.referenceValue(PIPELINE_FA, productMemberId, basePeriod), BigDecimal.ZERO),
                    Objects.requireNonNullElse(loaded.referenceValue(PIPELINE_FC, productMemberId, basePeriod), BigDecimal.ZERO),
                    Objects.requireNonNullElse(loaded.referenceValue(PIPELINE_HOT, productMemberId, basePeriod), BigDecimal.ZERO));
            }
            offTakeTrend = loaded.trend(OFFTAKE, productMemberId);
            offTakeL3 = offTakeTrend.l3();
            retailTrend = loaded.trend(RETAIL, productMemberId);
            retailL3 = retailTrend.l3();
            lastCycle = Objects.requireNonNullElse(loaded.previousRunTotal(productMemberId), BigDecimal.ZERO);
        }

        List<IndentPeriodCell> cells = new ArrayList<>();
        for (TimeBucket bucket : context.buckets()) {
            String periodId = bucket.getPeriod();
            TimePeriod period = context.periods().get(periodId);
            String label = period != null && period.getGrain() == Grain.PLANNING_WEEK
                    ? "W" + period.getSequenceInParent()
                    : (period != null ? period.getLabel() : periodId);
            boolean editable = context.writable()
                    && Boolean.TRUE.equals(bucket.getIsEditable())
                    && !Boolean.TRUE.equals(bucket.getIsLocked());
            cells.add(new IndentPeriodCell(
                    periodId,
                    label,
                    loaded.cell(productMemberId, periodId),
                    includeReference ? loaded.wasValue(productMemberId, bucket.getSequenceNo()) : null,
                    editable,
                    loaded.cellVersion(productMemberId, periodId)));
        }

        return new IndentLine(lineId, reference, stock, stockBreakdown, livePos, livePosBreakdown, pipeline,
                offTakeL3, offTakeTrend, retailL3, retailTrend, lastCycle, cells,
                loaded.lineVersion(productMemberId));
    }

    public LoadedCycle load(CycleContext context) {
        List<PlanningCombination> lines = combinations.findByDim2Member(context.dealerId()).stream()
                .filter(combination -> combination.getStatus() == CombinationStatus.ACTIVE)
                .toList();

        Map<String, Map<String, BigDecimal>> cells = new HashMap<>();
        Map<String, FactPlanning> cellFacts = new HashMap<>();
        for (FactPlanning fact : facts.findByWorkflowRunAndMeasure(context.cycleId(), MEASURE_DEALER_INDENT)) {
            if (!context.dealerId().equals(fact.getDim2Member())) {
                continue;
            }
            cells.computeIfAbsent(fact.getDim1Member(), key -> new HashMap<>())
                    .put(fact.getPeriod(), fact.getValue());
            cellFacts.put(factKey(fact.getDim1Member(), fact.getPeriod()), fact);
        }

        Map<String, Map<String, Map<String, BigDecimal>>> reference = new HashMap<>();
        for (FactPlanning fact : facts.findByWorkflowRunIsNullAndMeasureInAndDim2Member(
                REFERENCE_MEASURES, context.dealerId())) {
            reference.computeIfAbsent(fact.getMeasure(), key -> new HashMap<>())
                    .computeIfAbsent(fact.getDim1Member(), key -> new HashMap<>())
                    .put(fact.getPeriod(), fact.getValue());
        }

        WorkflowRun previousRun = previousRun(context.run());
        Map<String, Map<String, BigDecimal>> previousCells = new HashMap<>();
        Map<Integer, String> previousPeriodBySequence = new HashMap<>();
        if (previousRun != null) {
            for (FactPlanning fact : facts.findByWorkflowRunAndMeasure(
                    previousRun.getWorkflowRunId(), MEASURE_DEALER_INDENT)) {
                if (!context.dealerId().equals(fact.getDim2Member())) {
                    continue;
                }
                previousCells.computeIfAbsent(fact.getDim1Member(), key -> new HashMap<>())
                        .put(fact.getPeriod(), fact.getValue());
            }
            for (TimeBucket bucket : timeBuckets.findByWorkflowRunOrderBySequenceNoAsc(previousRun.getWorkflowRunId())) {
                previousPeriodBySequence.put(bucket.getSequenceNo(), bucket.getPeriod());
            }
        }

        return new LoadedCycle(context, lines, cells, cellFacts, reference, previousCells,
                previousPeriodBySequence, previousRun, dimensionMembers);
    }

    public String lineIdFor(DimensionMember product) {
        return "line-" + product.getMemberId();
    }

    public DimensionMember resolveProductFromLineId(String lineId) {
        String key = lineId.startsWith("line-") ? lineId.substring("line-".length()) : lineId;
        return dimensionMembers.findByMemberId(key)
                .filter(member -> FERT_LEVEL.equals(member.getLevel()))
                .or(() -> dimensionMembers.findByCodeAndLevel(key, FERT_LEVEL))
                .orElseThrow(() -> ApiException.notFound("ERR_LINE_NOT_FOUND",
                        "No FERT line exists with id " + lineId + "."));
    }

    public ProductReference toProductReference(DimensionMember member) {
        String name = member.getName() == null ? member.getCode() : member.getName();
        java.util.Map<String, String> attrs = parseAttributes(member.getAttributes());
        String model = firstNonBlank(attrs.get("model_code"), attrs.get("product_type"), modelOf(name));
        String subVertical = firstNonBlank(attrs.get("sub_vertical"));
        if (subVertical == null && member.getParent() != null) {
            subVertical = dimensionMembers.findByMemberId(member.getParent())
                    .map(DimensionMember::getName)
                    .orElse(null);
        }
        return new ProductReference(
                member.getMemberId(),
                member.getCode(),
                name,
                model,
                model,
                null,
                subVertical,
                tonnageOf(attrs.get("tonnage")),
                fuelOf(attrs.get("fuel")),
                applicationOf(name, attrs.get("body_type")),
                acTypeOf(attrs.get("ac")));
    }

    public Map<String, StockAgeTotals> stockAgingByProduct(Collection<String> dealerIds,
                                                            Collection<String> fertIds) {
        if (dealerIds.isEmpty() || fertIds.isEmpty()) {
            return Map.of();
        }
        Map<String, StockAgeTotals> totals = new HashMap<>();
        List<String> measures = List.of(STOCK_60_90, STOCK_90_180, STOCK_GT_180);
        for (FactPlanning fact : facts.findByWorkflowRunIsNullAndMeasureInAndDim1MemberInAndDim2MemberIn(
            measures, fertIds, dealerIds)) {
            StockAgeTotals current = totals.getOrDefault(fact.getDim1Member(), StockAgeTotals.ZERO);
            BigDecimal value = fact.getValue() == null ? BigDecimal.ZERO : fact.getValue();
            totals.put(fact.getDim1Member(), switch (fact.getMeasure()) {
            case STOCK_60_90 -> new StockAgeTotals(current.days60To90().add(value),
                current.days90To180(), current.over180());
            case STOCK_90_180 -> new StockAgeTotals(current.days60To90(),
                current.days90To180().add(value), current.over180());
            case STOCK_GT_180 -> new StockAgeTotals(current.days60To90(),
                current.days90To180(), current.over180().add(value));
            default -> current;
            });
        }
        return Map.copyOf(totals);
    }

    public record StockAgeTotals(BigDecimal days60To90, BigDecimal days90To180, BigDecimal over180) {
        private static final StockAgeTotals ZERO = new StockAgeTotals(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private static java.util.Map<String, String> parseAttributes(String attributes) {
        if (attributes == null || attributes.isBlank()) {
            return Map.of();
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node = ATTRIBUTES_JSON.readTree(attributes);
            if (node == null || !node.isObject()) {
                return Map.of();
            }
            java.util.Map<String, String> values = new LinkedHashMap<>();
            node.fieldNames().forEachRemaining(key ->
                    values.put(key, node.get(key).isNull() ? null : node.get(key).asText()));
            return values;
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static String tonnageOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        java.util.regex.Matcher number = java.util.regex.Pattern
                .compile("([0-9]+(?:\\.[0-9]+)?)").matcher(raw);
        return number.find() ? number.group(1) + "T" : raw;
    }

    private String cycleLabel(CycleContext context) {
        String basePeriod = context.run().getBasePeriod();
        String label = timePeriods.findByPeriodId(basePeriod).map(TimePeriod::getLabel).orElse(basePeriod);
        return "S&OP · " + label;
    }

    private String statusOf(CycleContext context) {
        if (context.run().getStatus() == RunStatus.CLOSED) {
            return "CLOSED";
        }
        return switch (context.task().getStatus()) {
            case SUBMITTED -> "SUBMITTED";
            case EXPIRED, CANCELLED -> "LOCKED";
            default -> "DRAFT";
        };
    }

    private BigDecimal bucketValue(LoadedCycle loaded, String periodId) {
        BigDecimal total = BigDecimal.ZERO;
        for (PlanningCombination combination : loaded.lines()) {
            BigDecimal value = loaded.cell(combination.getDim1Member(), periodId);
            if (value != null) {
                total = total.add(value);
            }
        }
        return total;
    }

    private String monthLabel(String monthId) {
        return timePeriods.findByPeriodId(monthId).map(TimePeriod::getLabel).orElse(monthId);
    }

    private WorkflowRun previousRun(WorkflowRun run) {
        if (run.getWorkflow() == null || run.getBasePeriod() == null) {
            return null;
        }
        return workflowRuns.findByWorkflow(run.getWorkflow()).stream()
                .filter(candidate -> !candidate.getWorkflowRunId().equals(run.getWorkflowRunId()))
                .filter(candidate -> candidate.getBasePeriod() != null
                        && candidate.getBasePeriod().compareTo(run.getBasePeriod()) < 0)
                .max(Comparator.comparing(WorkflowRun::getBasePeriod))
                .orElse(null);
    }

    private static String previousMonth(String periodId) {
        if (periodId == null || !periodId.matches("\\d{4}-M\\d{2}")) {
            return null;
        }
        int year = Integer.parseInt(periodId.substring(0, 4));
        int month = Integer.parseInt(periodId.substring(6));
        if (month <= 1) {
            year = year - 1;
            month = 12;
        } else {
            month = month - 1;
        }
        return String.format("%d-M%02d", year, month);
    }

    private static String codeOf(DimensionMember member) {
        return member.getSourceCode() != null ? member.getSourceCode() : member.getCode();
    }

    private static Integer versionOf(Integer version) {
        return version == null ? 0 : version;
    }

    private static String modelOf(String name) {
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0];
        }
        String number = parts[1].replaceAll("[^0-9].*$", "");
        return number.isEmpty() ? parts[0] + " " + parts[1] : parts[0] + " " + number;
    }

    private static String fuelOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("cng")) {
            return "CNG";
        }
        if (lower.contains("diesel")) {
            return "Diesel";
        }
        if (lower.contains("petrol")) {
            return "Petrol";
        }
        if (lower.contains("electric")) {
            return "Electric";
        }
        if (lower.contains("lng")) {
            return "LNG";
        }
        return raw;
    }

    private static String applicationOf(String name, String bodyType) {
        String lower = (name + " " + nullSafe(bodyType)).toLowerCase(Locale.ROOT);
        if (lower.contains("tipper")) {
            return "Tipper";
        }
        if (lower.contains("cargo")) {
            return "Cargo";
        }
        if (lower.contains("bus")) {
            return "Bus";
        }
        return null;
    }

    private static String acTypeOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("non-ac") || lower.contains("non ac")) {
            return "Non-AC";
        }
        if (lower.contains("ac")) {
            return "AC";
        }
        return null;
    }

    private static boolean matches(DimensionMember product, String search) {
        if (search == null || search.isBlank()) {
            return true;
        }
        String needle = search.toLowerCase(Locale.ROOT);
        return (product.getCode() != null && product.getCode().toLowerCase(Locale.ROOT).contains(needle))
                || (product.getName() != null && product.getName().toLowerCase(Locale.ROOT).contains(needle))
                || (product.getMemberId() != null && product.getMemberId().toLowerCase(Locale.ROOT).contains(needle));
    }

    private static Comparator<IndentLine> comparator(String sort) {
        String field = "lineId";
        boolean descending = false;
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(",");
            field = parts[0].trim();
            descending = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim());
        }
        Comparator<IndentLine> comparator = switch (field) {
            case "vehicleDescription", "description", "product.description" ->
                    Comparator.comparing(line -> nullSafe(line.product().description()));
            case "fertCode", "product.fertCode", "product.code" ->
                    Comparator.comparing(line -> nullSafe(line.product().fertCode()));
            case "stock" -> Comparator.comparing(line -> Objects.requireNonNullElse(line.stock(), BigDecimal.ZERO));
            case "lastCycle" -> Comparator.comparing(line -> Objects.requireNonNullElse(line.lastCycle(), BigDecimal.ZERO));
            default -> Comparator.comparing(IndentLine::lineId);
        };
        return descending ? comparator.reversed() : comparator;
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private static String factKey(String product, String period) {
        return product + "|" + period;
    }

    public static final class LoadedCycle {

        private final CycleContext context;
        private final List<PlanningCombination> lines;
        private final Map<String, Map<String, BigDecimal>> cells;
        private final Map<String, FactPlanning> cellFacts;
        private final Map<String, Map<String, Map<String, BigDecimal>>> reference;
        private final Map<String, Map<String, BigDecimal>> previousCells;
        private final Map<Integer, String> previousPeriodBySequence;
        private final WorkflowRun previousRun;
        private final DimensionMemberRepository dimensionMembers;
        private final Map<String, DimensionMember> productCache = new HashMap<>();

        private LoadedCycle(CycleContext context,
                            List<PlanningCombination> lines,
                            Map<String, Map<String, BigDecimal>> cells,
                            Map<String, FactPlanning> cellFacts,
                            Map<String, Map<String, Map<String, BigDecimal>>> reference,
                            Map<String, Map<String, BigDecimal>> previousCells,
                            Map<Integer, String> previousPeriodBySequence,
                            WorkflowRun previousRun,
                            DimensionMemberRepository dimensionMembers) {
            this.context = context;
            this.lines = lines;
            this.cells = cells;
            this.cellFacts = cellFacts;
            this.reference = reference;
            this.previousCells = previousCells;
            this.previousPeriodBySequence = previousPeriodBySequence;
            this.previousRun = previousRun;
            this.dimensionMembers = dimensionMembers;
        }

        public CycleContext context() {
            return context;
        }

        public List<PlanningCombination> lines() {
            return lines;
        }

        public WorkflowRun previousRun() {
            return previousRun;
        }

        public DimensionMember product(String productMemberId) {
            DimensionMember cached = productCache.get(productMemberId);
            if (cached != null) {
                return cached;
            }
            DimensionMember member = dimensionMembers.findByMemberId(productMemberId)
                    .orElseThrow(() -> ApiException.notFound("ERR_PRODUCT_NOT_FOUND",
                            "No product member exists with id " + productMemberId + "."));
            productCache.put(productMemberId, member);
            return member;
        }

        public BigDecimal cell(String productMemberId, String periodId) {
            return cells.getOrDefault(productMemberId, Map.of()).get(periodId);
        }

        public Integer cellVersion(String productMemberId, String periodId) {
            FactPlanning fact = cellFacts.get(factKey(productMemberId, periodId));
            if (fact == null || fact.getVersion() == null) {
                return 0;
            }
            return fact.getVersion();
        }

        public FactPlanning fact(String productMemberId, String periodId) {
            return cellFacts.get(factKey(productMemberId, periodId));
        }

        public int lineVersion(String productMemberId) {
            int version = 0;
            for (Map.Entry<String, FactPlanning> entry : cellFacts.entrySet()) {
                if (entry.getKey().startsWith(productMemberId + "|")
                        && entry.getValue().getVersion() != null) {
                    version = Math.max(version, entry.getValue().getVersion());
                }
            }
            return version;
        }

        public Map<String, Integer> lineVersions(Collection<String> productMemberIds) {
            Map<String, Integer> versions = new HashMap<>();
            for (String productMemberId : productMemberIds) {
                versions.put(productMemberId, lineVersion(productMemberId));
            }
            return versions;
        }

        public boolean hasEntries(String productMemberId) {
            Map<String, BigDecimal> productCells = cells.get(productMemberId);
            return productCells != null && !productCells.isEmpty();
        }

        public BigDecimal referenceValue(String measureId, String productMemberId, String periodId) {
            if (periodId == null) {
                return null;
            }
            return reference.getOrDefault(measureId, Map.of())
                    .getOrDefault(productMemberId, Map.of())
                    .get(periodId);
        }

        public DealerStockBreakdown stockBreakdown(String productMemberId, String periodId) {
            BigDecimal under60 = referenceValue(STOCK_LT_60, productMemberId, periodId);
            BigDecimal days60To90 = referenceValue(STOCK_60_90, productMemberId, periodId);
            BigDecimal days90To180 = referenceValue(STOCK_90_180, productMemberId, periodId);
            BigDecimal over180 = referenceValue(STOCK_GT_180, productMemberId, periodId);
            if (under60 == null && days60To90 == null && days90To180 == null && over180 == null) {
                return null;
            }
                BigDecimal total = valueOrZero(under60).add(valueOrZero(days60To90))
                    .add(valueOrZero(days90To180)).add(valueOrZero(over180));
            return new DealerStockBreakdown(valueOrZero(under60), valueOrZero(days60To90),
                    valueOrZero(days90To180), valueOrZero(over180), total);
        }

        public TrendBreakdown trend(String measureId, String productMemberId) {
                Map<String, BigDecimal> series = reference.getOrDefault(measureId, Map.of())
                    .getOrDefault(productMemberId, Map.of());
                List<Map.Entry<String, BigDecimal>> ordered = series.entrySet().stream()
                    .sorted(Map.Entry.<String, BigDecimal>comparingByKey(Comparator.reverseOrder()))
                    .toList();
                BigDecimal l3 = sum(ordered, 3);
                BigDecimal l6 = sum(ordered, 6);
                BigDecimal l12 = sum(ordered, 12);
                BigDecimal lysm = ordered.size() > 12 ? valueOrZero(ordered.get(12).getValue()) : BigDecimal.ZERO;
            return new TrendBreakdown(l3, l6, l12, lysm);
        }

        public BigDecimal previousRunTotal(String productMemberId) {
            Map<String, BigDecimal> productCells = previousCells.get(productMemberId);
            if (productCells == null || productCells.isEmpty()) {
                return null;
            }
                return productCells.values().stream().filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal wasValue(String productMemberId, Integer sequence) {
            if (previousRun == null || sequence == null) {
                return null;
            }
            String previousPeriod = previousPeriodBySequence.get(sequence);
            if (previousPeriod == null) {
                return null;
            }
            return previousCells.getOrDefault(productMemberId, Map.of()).get(previousPeriod);
        }

        private static BigDecimal sum(List<Map.Entry<String, BigDecimal>> ordered, int limit) {
            BigDecimal total = BigDecimal.ZERO;
            for (int i = 0; i < Math.min(limit, ordered.size()); i++) {
                total = total.add(valueOrZero(ordered.get(i).getValue()));
            }
            return total;
        }

        private static BigDecimal valueOrZero(BigDecimal value) {
            return value == null ? BigDecimal.ZERO : value;
        }
    }
}
