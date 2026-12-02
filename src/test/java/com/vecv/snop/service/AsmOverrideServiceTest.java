package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import com.vecv.snop.api.dto.AsmDtos.OverrideRequest;
import com.vecv.snop.api.error.ApiException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AsmOverrideServiceTest {

    @Test
    void valueEqualToDealerAggregateIsStoredAsNoOverride() {
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", null);
        DimensionMember vertical = member("P-VERT-HD", "VERTICAL", null);
        DimensionMember product = member("P-FERT-HD", "FERT", "P-VERT-HD");
        DimensionMember dealer = member("D-ONE", "DEALER", "D-CSM-N");
        AsmCycleContext context = context(cluster, vertical, dealer);
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        PlanningCombinationRepository combinations = mock(PlanningCombinationRepository.class);
        FactPlanningRepository facts = mock(FactPlanningRepository.class);
        AuditLogStateStore states = mock(AuditLogStateStore.class);
        when(contexts.resolveForWrite(any(), eq("RUN-1"))).thenReturn(context);
        when(contexts.resolve(any(), eq("RUN-1"))).thenReturn(context);
        when(combinations.findByDim2Member("D-ONE")).thenReturn(List.of(combination()));
        when(members.findByMemberId("P-FERT-HD")).thenReturn(Optional.of(product));
        when(facts.findByWorkflowRunAndMeasure("RUN-1", AsmModerationService.MEASURE_DEALER_INDENT))
                .thenReturn(List.of(fact(AsmModerationService.MEASURE_DEALER_INDENT, "D-ONE", "P1", "8")));
        when(facts.findByWorkflowRunAndMeasure("RUN-1", AsmModerationService.MEASURE_CSM_INDENT))
                .thenReturn(List.of());
        when(facts.findByWorkflowRunAndMeasureAndPeriodAndDim1MemberAndDim2Member(
                "RUN-1", AsmModerationService.MEASURE_CSM_INDENT, "P1", "P-FERT-HD", "D-CSM-N"))
                .thenReturn(Optional.empty());
        when(states.findLatestByFert(eq("RUN-1"), eq("D-CSM-N"), eq("P-VERT-HD"), anyCollection()))
            .thenReturn(Map.of());
        when(states.append(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(),
            any(BigDecimal.class), any(BigDecimal.class), nullable(String.class)))
            .thenReturn(new AuditLogStateStore.State(11L, null));

        AsmModerationService service = new AsmModerationService(contexts, members, combinations, facts, states, null);
        AsmLine updated = service.updateOverride(jwt(), "RUN-1", "P-FERT-HD", "\"v0\"",
                new OverrideRequest(Map.of("W1", 8), null));

        assertThat(updated.overridden()).isFalse();
        assertThat(updated.periods().get(0).current()).isEqualByComparingTo("8");
        verify(facts, never()).saveAndFlush(any(FactPlanning.class));
    }

        @Test
        void invalidNegativeValueDoesNotPersistLineStateOrFact() {
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", null);
        DimensionMember vertical = member("P-VERT-HD", "VERTICAL", null);
        DimensionMember product = member("P-FERT-HD", "FERT", "P-VERT-HD");
        DimensionMember dealer = member("D-ONE", "DEALER", "D-CSM-N");
        AsmCycleContext context = context(cluster, vertical, dealer);
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        PlanningCombinationRepository combinations = mock(PlanningCombinationRepository.class);
        FactPlanningRepository facts = mock(FactPlanningRepository.class);
        AuditLogStateStore states = mock(AuditLogStateStore.class);
        when(contexts.resolveForWrite(any(), eq("RUN-1"))).thenReturn(context);
        when(contexts.resolve(any(), eq("RUN-1"))).thenReturn(context);
        when(combinations.findByDim2Member("D-ONE")).thenReturn(List.of(combination()));
        when(members.findByMemberId("P-FERT-HD")).thenReturn(Optional.of(product));
        when(facts.findByWorkflowRunAndMeasure("RUN-1", AsmModerationService.MEASURE_DEALER_INDENT))
            .thenReturn(List.of(fact(AsmModerationService.MEASURE_DEALER_INDENT, "D-ONE", "P1", "8")));
        when(facts.findByWorkflowRunAndMeasure("RUN-1", AsmModerationService.MEASURE_CSM_INDENT))
            .thenReturn(List.of());
        when(facts.findByWorkflowRunAndMeasureAndPeriodAndDim1MemberAndDim2Member(
            "RUN-1", AsmModerationService.MEASURE_CSM_INDENT, "P1", "P-FERT-HD", "D-CSM-N"))
            .thenReturn(Optional.empty());
        when(states.findLatestByFert(eq("RUN-1"), eq("D-CSM-N"), eq("P-VERT-HD"), anyCollection()))
            .thenReturn(Map.of());

        AsmModerationService service = new AsmModerationService(contexts, members, combinations, facts, states, null);

        assertThatThrownBy(() -> service.updateOverride(jwt(), "RUN-1", "P-FERT-HD", "\"v0\"",
            new OverrideRequest(Map.of("W1", -1), null)))
            .isInstanceOf(ApiException.class)
            .extracting(exception -> ((ApiException) exception).getErrorCode())
            .isEqualTo("ERR_INVALID_QUANTITY");

        verify(states, never()).append(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(),
            any(BigDecimal.class), any(BigDecimal.class), nullable(String.class));
        verify(facts, never()).saveAndFlush(any(FactPlanning.class));
        verify(facts, never()).delete(any(FactPlanning.class));
        }

    private static Jwt jwt() {
        return Jwt.withTokenValue("test-token").header("alg", "none").claim("sub", "U-C-CSMN").build();
    }

    private static AsmCycleContext context(DimensionMember cluster, DimensionMember vertical, DimensionMember dealer) {
        WorkflowRun run = new WorkflowRun();
        run.setWorkflowRunId("RUN-1");
        run.setScenario("SC-BASE");
        run.setStatus(RunStatus.OPEN);
        WorkflowTask task = new WorkflowTask();
        task.setTaskId("TK-CSM-N");
        task.setStatus(TaskStatus.OPEN);
        task.setCutoffDate(LocalDate.of(2099, 12, 31));
        TimeBucket bucket = new TimeBucket();
        bucket.setPeriod("P1");
        bucket.setSequenceNo(1);
        return new AsmCycleContext(cluster, vertical, run, task, List.of(bucket), Map.of(),
                Instant.parse("2099-12-31T23:59:59Z"), true, List.of(dealer), List.of("D-ONE"));
    }

    private static DimensionMember member(String memberId, String level, String parent) {
        DimensionMember member = new DimensionMember();
        member.setMemberId(memberId);
        member.setLevel(level);
        member.setParent(parent);
        member.setCode(memberId);
        member.setName(memberId);
        member.setIsActive(true);
        return member;
    }

    private static PlanningCombination combination() {
        PlanningCombination combination = new PlanningCombination();
        combination.setDim1Member("P-FERT-HD");
        combination.setDim2Member("D-ONE");
        combination.setStatus(CombinationStatus.ACTIVE);
        return combination;
    }

    private static FactPlanning fact(String measure, String dealer, String period, String value) {
        FactPlanning fact = new FactPlanning();
        fact.setWorkflowRun("RUN-1");
        fact.setMeasure(measure);
        fact.setDim1Member("P-FERT-HD");
        fact.setDim2Member(dealer);
        fact.setPeriod(period);
        fact.setValue(new BigDecimal(value));
        return fact;
    }
}
