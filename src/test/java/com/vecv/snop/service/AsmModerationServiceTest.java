package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import com.vecv.snop.api.dto.AsmDtos.LineFilters;
import com.vecv.snop.api.dto.AsmDtos.PeriodValue;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.FactPlanning;
import com.vecv.snop.domain.PlanningCombination;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.WorkflowTask;
import com.vecv.snop.domain.enums.CombinationStatus;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.domain.enums.TaskStatus;
import com.vecv.snop.repository.AuditLogStateStore;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.FactPlanningRepository;
import com.vecv.snop.repository.PlanningCombinationRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AsmModerationServiceTest {

    @Test
    void gridAggregatesOnlySubmittedDirectClusterDealersAndAssignedVertical() {
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", null);
        DimensionMember vertical = member("P-VERT-HD", "VERTICAL", null);
        DimensionMember hdFert = member("P-FERT-HD", "FERT", "P-VERT-HD", "{\"sub_vertical\":\"HCV\"}");
        DimensionMember otherHdFert = member("P-FERT-HD-OTHER", "FERT", "P-VERT-HD", "{\"sub_vertical\":\"19T\"}");
        DimensionMember lmdFert = member("P-FERT-LMD", "FERT", "P-VERT-LMD");
        DimensionMember dealerOne = member("D-ONE", "DEALER", "D-CSM-N");
        DimensionMember dealerTwo = member("D-TWO", "DEALER", "D-CSM-N");
        DimensionMember dealerNotSubmitted = member("D-NOT-SUBMITTED", "DEALER", "D-CSM-N");
        DimensionMember otherClusterDealer = member("D-OTHER", "DEALER", "D-CSM-S");
        AsmCycleContext context = context(cluster, vertical,
                List.of(dealerOne, dealerTwo, dealerNotSubmitted, otherClusterDealer),
                List.of("D-ONE", "D-TWO"));

        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        PlanningCombinationRepository combinations = mock(PlanningCombinationRepository.class);
        FactPlanningRepository facts = mock(FactPlanningRepository.class);
        AuditLogStateStore states = mock(AuditLogStateStore.class);
        when(contexts.resolve(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("RUN-1")))
                .thenReturn(context);
        when(members.findByParentAndLevel("D-CSM-N", "DEALER"))
                .thenReturn(List.of(dealerOne, dealerTwo, dealerNotSubmitted));
        when(combinations.findByDim2Member("D-ONE"))
                .thenReturn(List.of(combination("P-FERT-HD", "D-ONE"),
                        combination("P-FERT-HD-OTHER", "D-ONE"), combination("P-FERT-LMD", "D-ONE")));
        when(combinations.findByDim2Member("D-TWO"))
                .thenReturn(List.of(combination("P-FERT-HD", "D-TWO")));
        when(members.findByMemberId("P-FERT-HD")).thenReturn(Optional.of(hdFert));
        when(members.findByMemberId("P-FERT-HD-OTHER")).thenReturn(Optional.of(otherHdFert));
        when(members.findByMemberId("P-FERT-LMD")).thenReturn(Optional.of(lmdFert));
        when(facts.findByWorkflowRunAndMeasure("RUN-1", AsmModerationService.MEASURE_DEALER_INDENT))
                .thenReturn(List.of(
                        fact("P-FERT-HD", "D-ONE", "P1", "5"),
                        fact("P-FERT-HD", "D-TWO", "P1", "3"),
                        fact("P-FERT-HD", "D-NOT-SUBMITTED", "P1", "50"),
                        fact("P-FERT-HD", "D-OTHER", "P1", "99"),
                        fact("P-FERT-HD", "D-ONE", "P2", "4")));
        when(facts.findByWorkflowRunAndMeasure("RUN-1", AsmModerationService.MEASURE_CSM_INDENT))
                .thenReturn(List.of());
        when(states.findLatestByFert(eq("RUN-1"), eq("D-CSM-N"), eq("P-VERT-HD"),
                org.mockito.ArgumentMatchers.anyCollection())).thenReturn(Map.of());

        AsmModerationService service = new AsmModerationService(contexts, members, combinations, facts, states, null);
        List<AsmLine> lines = service.listLines(jwt(), "RUN-1", null,
                new LineFilters(List.of("HCV"), null), 1, 100).lines();

        assertThat(lines).hasSize(1);
        AsmLine line = lines.get(0);
        assertThat(line.fertCode()).isEqualTo("P-FERT-HD");
        assertThat(value(line, "W1").submitted()).isEqualByComparingTo("8");
        assertThat(value(line, "W1").current()).isEqualByComparingTo("8");
        assertThat(value(line, "W2").submitted()).isEqualByComparingTo("4");
        assertThat(value(line, "W3").submitted()).isEqualByComparingTo("0");
    }

    @Test
    void dealerFiltersDoNotChangeClusterTotalsAndDealerMatchSupportsAnyOrAll() {
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", null);
        DimensionMember vertical = member("P-VERT-HD", "VERTICAL", null);
        DimensionMember hdFert = member("P-FERT-HD", "FERT", "P-VERT-HD",
                "{\"sub_vertical\":\"HCV\",\"eicher_segment\":\"R\",\"model_code\":\"Pro 6028\",\"tonnage\":\"10T\",\"fuel\":\"Diesel\",\"ac\":\"AC\"}");
        DimensionMember otherHdFert = member("P-FERT-HD-OTHER", "FERT", "P-VERT-HD",
                "{\"sub_vertical\":\"HCV\",\"eicher_segment\":\"S\",\"model_code\":\"Pro 3016\",\"tonnage\":\"4.5T\",\"fuel\":\"CNG\",\"ac\":\"Non-AC\"}");
        DimensionMember noEntryFert = member("P-FERT-HD-NOENTRY", "FERT", "P-VERT-HD");
        DimensionMember dealerOne = member("D-ONE", "DEALER", "D-CSM-N");
        DimensionMember dealerTwo = member("D-TWO", "DEALER", "D-CSM-N");
        AsmCycleContext context = context(cluster, vertical, List.of(dealerOne, dealerTwo), List.of("D-ONE", "D-TWO"));
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        PlanningCombinationRepository combinations = mock(PlanningCombinationRepository.class);
        FactPlanningRepository facts = mock(FactPlanningRepository.class);
        AuditLogStateStore states = mock(AuditLogStateStore.class);
        when(contexts.resolve(any(), eq("RUN-1"))).thenReturn(context);
        when(combinations.findByDim2Member("D-ONE")).thenReturn(List.of(
                combination("P-FERT-HD", "D-ONE"), combination("P-FERT-HD-OTHER", "D-ONE"),
                combination("P-FERT-HD-NOENTRY", "D-ONE")));
        when(combinations.findByDim2Member("D-TWO")).thenReturn(List.of(combination("P-FERT-HD", "D-TWO")));
        when(members.findByMemberId("P-FERT-HD")).thenReturn(Optional.of(hdFert));
        when(members.findByMemberId("P-FERT-HD-OTHER")).thenReturn(Optional.of(otherHdFert));
        when(members.findByMemberId("P-FERT-HD-NOENTRY")).thenReturn(Optional.of(noEntryFert));
        when(facts.findByWorkflowRunAndMeasure("RUN-1", AsmModerationService.MEASURE_DEALER_INDENT))
                .thenReturn(List.of(
                        fact("P-FERT-HD", "D-ONE", "P1", "5"),
                        fact("P-FERT-HD", "D-TWO", "P1", "3"),
                        fact("P-FERT-HD-OTHER", "D-ONE", "P1", "2")));
        FactPlanning overrideFact = fact("P-FERT-HD-OTHER", "D-CSM-N", "P1", "5");
        overrideFact.setMeasure(AsmModerationService.MEASURE_CSM_INDENT);
        when(facts.findByWorkflowRunAndMeasure("RUN-1", AsmModerationService.MEASURE_CSM_INDENT))
                .thenReturn(List.of(overrideFact));
        when(states.findLatestByFert(eq("RUN-1"), eq("D-CSM-N"), eq("P-VERT-HD"),
                org.mockito.ArgumentMatchers.anyCollection())).thenReturn(Map.of());
        IndentReadService productReferences = new IndentReadService(null, null, members, null, null, null, null);
        AsmModerationService service = new AsmModerationService(contexts, members, combinations, facts, states, productReferences);

        List<AsmLine> anyDealer = service.listLines(jwt(), "RUN-1", null,
                new LineFilters(null, null, List.of("D-ONE", "D-TWO"), "ANY"), 1, 100).lines();
        List<AsmLine> allDealers = service.listLines(jwt(), "RUN-1", null,
                new LineFilters(null, null, List.of("D-ONE", "D-TWO"), "ALL"), 1, 100).lines();

        assertThat(anyDealer).hasSize(2);
        assertThat(allDealers).extracting(AsmLine::fertCode).containsExactly("P-FERT-HD");
        assertThat(value(allDealers.get(0), "W1").submitted()).isEqualByComparingTo("8");

        List<AsmLine> productFacets = service.listLines(jwt(), "RUN-1", null,
                new LineFilters(List.of("HCV"), null, List.of("R"), List.of("Pro 6028"), List.of("10T"),
                        List.of("Diesel"), List.of("AC"), null, null, null), 1, 100).lines();
        assertThat(productFacets).extracting(AsmLine::fertCode).containsExactly("P-FERT-HD");
        List<AsmLine> nonAcFacet = service.listLines(jwt(), "RUN-1", null,
                new LineFilters(null, null, null, null, null, null, List.of("NonAC"), null, null, null),
                1, 100).lines();
        assertThat(nonAcFacet).extracting(AsmLine::fertCode).containsExactly("P-FERT-HD-OTHER");

        IndentReadService stockReferences = mock(IndentReadService.class);
        when(stockReferences.stockAgingByProduct(any(), any()))
                .thenReturn(Map.of("P-FERT-HD-NOENTRY", new IndentReadService.StockAgeTotals(
                        BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)));
        AsmModerationService statusService = new AsmModerationService(
                contexts, members, combinations, facts, states, stockReferences);
        List<AsmLine> noEntryAndAged = statusService.listLines(jwt(), "RUN-1", null,
                new LineFilters(null, null, null, null, null, null, null,
                        List.of("noentry", "aged60"), null, null), 1, 100).lines();
        assertThat(noEntryAndAged).extracting(AsmLine::fertCode).containsExactly("P-FERT-HD-NOENTRY");
        List<AsmLine> exceptions = statusService.listLines(jwt(), "RUN-1", null,
                new LineFilters(null, null, null, null, null, null, null,
                        List.of("exception"), null, null), 1, 100).lines();
        assertThat(exceptions).extracting(AsmLine::fertCode).containsExactly("P-FERT-HD-OTHER");
    }

    private static PeriodValue value(AsmLine line, String period) {
        return line.periods().stream().filter(cell -> cell.period().equals(period)).findFirst().orElseThrow();
    }

    private static Jwt jwt() {
        return Jwt.withTokenValue("test-token").header("alg", "none").claim("sub", "U-C-CSMN").build();
    }

    private static AsmCycleContext context(DimensionMember cluster, DimensionMember vertical,
                                           List<DimensionMember> dealers, List<String> submittedDealers) {
        WorkflowRun run = new WorkflowRun();
        run.setWorkflowRunId("RUN-1");
        run.setScenario("SC-BASE");
        run.setStatus(RunStatus.OPEN);
        WorkflowTask task = new WorkflowTask();
        task.setTaskId("TK-CSM-N");
        task.setStatus(TaskStatus.OPEN);
        task.setCutoffDate(LocalDate.of(2099, 12, 31));
        TimeBucket first = new TimeBucket();
        first.setPeriod("P1");
        first.setSequenceNo(1);
        TimeBucket second = new TimeBucket();
        second.setPeriod("P2");
        second.setSequenceNo(2);
        TimeBucket third = new TimeBucket();
        third.setPeriod("P3");
        third.setSequenceNo(3);
        return new AsmCycleContext(cluster, vertical, run, task, List.of(first, second, third), Map.of(),
                Instant.parse("2099-12-31T23:59:59Z"), true, dealers, submittedDealers);
    }

    private static DimensionMember member(String memberId, String level, String parent) {
                return member(memberId, level, parent, null);
        }

        private static DimensionMember member(String memberId, String level, String parent, String attributes) {
        DimensionMember member = new DimensionMember();
        member.setMemberId(memberId);
        member.setLevel(level);
        member.setParent(parent);
        member.setCode(memberId);
        member.setName(memberId);
        member.setIsActive(true);
                member.setAttributes(attributes);
        return member;
    }

    private static PlanningCombination combination(String product, String dealer) {
        PlanningCombination combination = new PlanningCombination();
        combination.setDim1Member(product);
        combination.setDim2Member(dealer);
        combination.setStatus(CombinationStatus.ACTIVE);
        return combination;
    }

    private static FactPlanning fact(String product, String dealer, String period, String value) {
        FactPlanning fact = new FactPlanning();
        fact.setWorkflowRun("RUN-1");
        fact.setMeasure(AsmModerationService.MEASURE_DEALER_INDENT);
        fact.setDim1Member(product);
        fact.setDim2Member(dealer);
        fact.setPeriod(period);
        fact.setValue(new BigDecimal(value));
        return fact;
    }
}
