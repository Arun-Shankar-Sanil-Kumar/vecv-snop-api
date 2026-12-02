package com.vecv.snop.service;

import com.vecv.snop.domain.FactPlanning;
import com.vecv.snop.domain.PlanningCombination;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.TimePeriod;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.enums.CombinationStatus;
import com.vecv.snop.domain.enums.Grain;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.FactPlanningRepository;
import com.vecv.snop.repository.PlanningCombinationRepository;
import com.vecv.snop.repository.TimeBucketRepository;
import com.vecv.snop.repository.TimePeriodRepository;
import com.vecv.snop.repository.WorkflowRunRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IndentReadServiceDecimalAggregateTest {

    @Test
    void cycleTotalAddsFractionalFactValuesExactly() {
        String dealerId = "D-1";
        String cycleId = "C-1";
        String periodId = "2026-M08";
        WorkflowRun run = new WorkflowRun();
        run.setWorkflowRunId(cycleId);

        TimeBucket bucket = new TimeBucket();
        bucket.setPeriod(periodId);
        TimePeriod period = new TimePeriod();
        period.setPeriodId(periodId);
        period.setGrain(Grain.MONTH);
        CycleContext context = new CycleContext(
                dealerId, null, run, null, List.of(bucket), Map.of(periodId, period), null, false);

        PlanningCombination firstLine = line("P-1", dealerId);
        PlanningCombination secondLine = line("P-2", dealerId);
        PlanningCombinationRepository combinations = mock(PlanningCombinationRepository.class);
        FactPlanningRepository facts = mock(FactPlanningRepository.class);
        when(combinations.findByDim2Member(dealerId)).thenReturn(List.of(firstLine, secondLine));
        when(facts.findByWorkflowRunAndMeasure(cycleId, IndentReadService.MEASURE_DEALER_INDENT))
                .thenReturn(List.of(
                        fact("F-1", "P-1", dealerId, periodId, "12.3456"),
                        fact("F-2", "P-2", dealerId, periodId, "0.0001")));
        when(facts.findByWorkflowRunIsNullAndMeasureInAndDim2Member(anyCollection(), eq(dealerId)))
                .thenReturn(List.of());

        IndentReadService service = new IndentReadService(
                mock(CycleContextService.class), combinations, mock(DimensionMemberRepository.class), facts,
                mock(WorkflowRunRepository.class), mock(TimeBucketRepository.class), mock(TimePeriodRepository.class));

        BigDecimal total = service.totals(service.load(context)).months().get(0).value();

        assertThat(total).isEqualByComparingTo("12.3457");

        FactPlanning age60To90One = fact("A-1", "P-1", dealerId, periodId, "2");
        age60To90One.setMeasure("StockAging60to90");
        FactPlanning age60To90Two = fact("A-2", "P-1", "D-2", periodId, "3");
        age60To90Two.setMeasure("StockAging60to90");
        FactPlanning age90To180 = fact("A-3", "P-1", dealerId, periodId, "4");
        age90To180.setMeasure("StockAging90to180");
        FactPlanning over180 = fact("A-4", "P-1", "D-2", periodId, "6");
        over180.setMeasure("StockAgingGt180");
        when(facts.findByWorkflowRunIsNullAndMeasureInAndDim1MemberInAndDim2MemberIn(
                anyCollection(), anyCollection(), anyCollection()))
                .thenReturn(List.of(age60To90One, age60To90Two, age90To180, over180));

        assertThat(service.stockAgingByProduct(List.of(dealerId, "D-2"), List.of("P-1")).get("P-1"))
                .isEqualTo(new IndentReadService.StockAgeTotals(
                        new BigDecimal("5"), new BigDecimal("4"), new BigDecimal("6")));
    }

    private static PlanningCombination line(String productMemberId, String dealerId) {
        PlanningCombination line = new PlanningCombination();
        line.setDim1Member(productMemberId);
        line.setDim2Member(dealerId);
        line.setStatus(CombinationStatus.ACTIVE);
        return line;
    }

    private static FactPlanning fact(String factId, String productMemberId, String dealerId,
                                     String periodId, String value) {
        FactPlanning fact = new FactPlanning();
        fact.setFactId(factId);
        fact.setWorkflowRun("C-1");
        fact.setMeasure(IndentReadService.MEASURE_DEALER_INDENT);
        fact.setPeriod(periodId);
        fact.setDim1Member(productMemberId);
        fact.setDim2Member(dealerId);
        fact.setValue(new BigDecimal(value));
        return fact;
    }
}