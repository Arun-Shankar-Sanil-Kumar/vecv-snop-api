package com.vecv.snop.service;

import com.vecv.snop.api.dto.IndentDtos.AddIndentLineRequest;
import com.vecv.snop.api.dto.IndentDtos.BatchCell;
import com.vecv.snop.api.dto.IndentDtos.CellBatchSaveRequest;
import com.vecv.snop.api.dto.IndentDtos.CellSaveRequest;
import com.vecv.snop.api.dto.IndentDtos.IndentBatchResult;
import com.vecv.snop.api.dto.IndentDtos.IndentCell;
import com.vecv.snop.api.dto.IndentDtos.IndentLine;
import com.vecv.snop.api.dto.IndentDtos.RejectedCell;
import com.vecv.snop.api.error.ApiError;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.FactPlanning;
import com.vecv.snop.domain.PlanningCombination;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.enums.CombinationStatus;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.FactPlanningRepository;
import com.vecv.snop.repository.PlanningCombinationRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IndentCommandService {

    private static final String OPERATOR_ADD_LINE = "addDealerIndentLine";

    private final CycleContextService contexts;
    private final IndentReadService read;
    private final FactPlanningRepository facts;
    private final PlanningCombinationRepository combinations;
    private final DimensionMemberRepository dimensionMembers;
    private final IdempotencyStore idempotency;

    public IndentCommandService(CycleContextService contexts,
                                IndentReadService read,
                                FactPlanningRepository facts,
                                PlanningCombinationRepository combinations,
                                DimensionMemberRepository dimensionMembers,
                                IdempotencyStore idempotency) {
        this.contexts = contexts;
        this.read = read;
        this.facts = facts;
        this.combinations = combinations;
        this.dimensionMembers = dimensionMembers;
        this.idempotency = idempotency;
    }

    @Transactional
    public IndentCell saveCell(String dealerId, String cycleId, String lineId, String periodId,
                               CellSaveRequest request) {
        CycleContext context = contexts.resolve(dealerId, cycleId);
        contexts.requireWritable(context);
        DimensionMember product = read.resolveProductFromLineId(lineId);
        requireEditablePeriod(context, periodId);

        FactPlanning fact = facts
                .findByWorkflowRunAndMeasureAndPeriodAndDim1MemberAndDim2Member(
                        cycleId, IndentReadService.MEASURE_DEALER_INDENT, periodId,
                        product.getMemberId(), dealerId)
                .orElse(null);

        if (fact == null) {
            if (request.expectedVersion() != 0) {
                throw ApiException.conflict("ERR_VERSION_CONFLICT",
                        "Cell " + lineId + "/" + periodId + " has no saved value yet, so expectedVersion must be 0.");
            }
            fact = newFact(cycleId, context, periodId, product.getMemberId(), request.value());
            fact.setDim2Member(dealerId);
        } else {
            int actual = fact.getVersion() == null ? 0 : fact.getVersion();
            if (request.expectedVersion() != actual) {
                throw ApiException.conflict("ERR_VERSION_CONFLICT",
                        "Cell " + lineId + "/" + periodId + " is at version " + actual
                                + " but the request expected version " + request.expectedVersion() + ".");
            }
            fact.setValue(request.value());
        }

        FactPlanning saved = facts.saveAndFlush(fact);
        return toIndentCell(saved, product.getMemberId(), dealerId);
    }

    @Transactional
    public IndentBatchResult batch(String dealerId, String cycleId, CellBatchSaveRequest request) {
        CycleContext context = contexts.resolve(dealerId, cycleId);
        contexts.requireWritable(context);
        IndentReadService.LoadedCycle loaded = read.load(context);

        List<IndentCell> saved = new ArrayList<>();
        List<RejectedCell> rejected = new ArrayList<>();
        List<PendingWrite> writes = new ArrayList<>();

        for (BatchCell cell : request.cells()) {
            try {
                DimensionMember product = read.resolveProductFromLineId(cell.lineId());
                requireEditablePeriod(context, cell.periodId());
                int snapshot = loaded.cellVersion(product.getMemberId(), cell.periodId());
                if (cell.expectedVersion() != snapshot) {
                    rejected.add(rejected(cell, "ERR_VERSION_CONFLICT",
                            "Cell " + cell.lineId() + "/" + cell.periodId() + " is at version " + snapshot
                                    + " but the request expected version " + cell.expectedVersion() + "."));
                    continue;
                }
                FactPlanning fact = loaded.fact(product.getMemberId(), cell.periodId());
                writes.add(new PendingWrite(fact, product.getMemberId(), cell));
            } catch (ApiException exception) {
                rejected.add(rejected(cell, exception.getErrorCode(), exception.getMessage()));
            }
        }

        for (PendingWrite write : writes) {
            FactPlanning fact = write.fact();
            if (fact == null) {
                fact = newFact(cycleId, context, write.cell().periodId(), write.productMemberId(), write.cell().value());
                fact.setDim2Member(dealerId);
            } else {
                fact.setValue(write.cell().value());
            }
            FactPlanning stored = facts.saveAndFlush(fact);
            saved.add(toIndentCell(stored, write.productMemberId(), dealerId));
        }

        return new IndentBatchResult(saved, rejected);
    }

    @Transactional
    public IndentLine addLine(String dealerId, String cycleId, AddIndentLineRequest request, String idempotencyKey) {
        IndentLine replay = idempotency.replay(OPERATOR_ADD_LINE, dealerId, cycleId, idempotencyKey, IndentLine.class);
        if (replay != null) {
            return replay;
        }

        CycleContext context = contexts.resolve(dealerId, cycleId);
        contexts.requireWritable(context);

        DimensionMember product = dimensionMember(request.productMemberId());
        if (!IndentReadService.FERT_LEVEL.equals(product.getLevel())) {
            throw ApiException.unprocessable("ERR_NOT_A_FERT",
                    "Member " + request.productMemberId() + " is not a FERT product and cannot be added.");
        }
        if (Boolean.FALSE.equals(product.getIsActive())) {
            throw ApiException.unprocessable("ERR_PRODUCT_INACTIVE",
                    "Product " + request.productMemberId() + " is inactive.");
        }

        PlanningCombination existing = combinations.findByDim2Member(dealerId).stream()
                .filter(combination -> combination.getDim1Member().equals(product.getMemberId()))
                .findFirst()
                .orElse(null);
        if (existing != null && existing.getStatus() == CombinationStatus.ACTIVE) {
            throw ApiException.conflict("ERR_LINE_EXISTS",
                    "Line " + read.lineIdFor(product) + " already exists in cycle " + cycleId + ".");
        }

        PlanningCombination combination = existing != null ? existing : new PlanningCombination();
        if (existing == null) {
            combination.setComboId("C-" + UUID.randomUUID());
            combination.setTenant(tenantFor(dealerId));
            combination.setDim2Dimension("MARKET_DOMESTIC");
            combination.setNote("Added by dealer during " + cycleId);
        }
        combination.setDim1Member(product.getMemberId());
        combination.setDim2Member(dealerId);
        combination.setStatus(CombinationStatus.ACTIVE);
        PlanningCombination stored = combinations.save(combination);

        IndentReadService.LoadedCycle loaded = read.load(context);
        IndentLine line = read.line(stored, loaded, true, true);
        idempotency.remember(OPERATOR_ADD_LINE, dealerId, cycleId, idempotencyKey, line);
        return line;
    }

    private String tenantFor(String dealerId) {
        return combinations.findByDim2Member(dealerId).stream()
                .map(PlanningCombination::getTenant)
                .filter(tenant -> tenant != null && !tenant.isBlank())
                .findFirst()
                .orElse("VECV");
    }

    private DimensionMember dimensionMember(String memberId) {
        return dimensionMembers.findByMemberId(memberId)
                .orElseThrow(() -> ApiException.notFound("ERR_PRODUCT_NOT_FOUND",
                        "No member exists with id " + memberId + "."));
    }

    private static void requireEditablePeriod(CycleContext context, String periodId) {
        TimeBucket bucket = context.buckets().stream()
                .filter(candidate -> candidate.getPeriod().equals(periodId))
                .findFirst()
                .orElseThrow(() -> ApiException.unprocessable("ERR_PERIOD_NOT_IN_CYCLE",
                        "Period " + periodId + " is outside the horizon of cycle " + context.cycleId() + "."));
        if (!Boolean.TRUE.equals(bucket.getIsEditable()) || Boolean.TRUE.equals(bucket.getIsLocked())) {
            throw ApiException.conflict("ERR_CELL_LOCKED",
                    "Period " + periodId + " is locked in cycle " + context.cycleId() + ".");
        }
    }

    private static IndentCell toIndentCell(FactPlanning fact, String productMemberId, String dealerId) {
        return new IndentCell(
                fact.getFactId(),
                fact.getMeasure(),
                fact.getPeriod(),
                productMemberId,
                dealerId,
                fact.getValue(),
                fact.getVersion() == null ? 0 : fact.getVersion(),
                fact.getUpdatedAt());
    }

    private static FactPlanning newFact(String cycleId, CycleContext context, String periodId,
                                        String productMemberId, BigDecimal value) {
        FactPlanning fact = new FactPlanning();
        fact.setFactId(factId(cycleId, productMemberId, periodId));
        fact.setWorkflowRun(cycleId);
        fact.setScenario(context.run().getScenario());
        fact.setMeasure(IndentReadService.MEASURE_DEALER_INDENT);
        fact.setPeriod(periodId);
        fact.setDim1Member(productMemberId);
        fact.setValue(value);
        fact.setUpdatedAt(java.time.Instant.now());
        return fact;
    }
    private static String factId(String cycleId, String productMemberId, String periodId) {
        return cycleId + "::" + IndentReadService.MEASURE_DEALER_INDENT + "::" + productMemberId + "::" + periodId;
    }

    private static RejectedCell rejected(BatchCell cell, String errorCode, String message) {
        String requestId = UUID.randomUUID().toString();
        return new RejectedCell(cell.lineId(), cell.periodId(),
                ApiError.of(errorCode, "CONFLICT", false, message, requestId));
    }

    private record PendingWrite(FactPlanning fact, String productMemberId, BatchCell cell) {
    }
}
