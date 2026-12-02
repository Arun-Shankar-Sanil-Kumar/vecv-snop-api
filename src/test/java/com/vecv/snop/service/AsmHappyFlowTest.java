package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import com.vecv.snop.api.dto.AsmDtos.OverrideRequest;
import com.vecv.snop.api.dto.AsmDtos.SubmissionResponse;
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
import com.vecv.snop.repository.WorkflowTaskRepository;
import com.fasterxml.jackson.databind.node.TextNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AsmHappyFlowTest {

    @Test
    void testOnlyReferenceFixtureSupportsAggregateOverrideClearSubmitAndReopen() {
        Fixture fixture = fixture();
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").claim("sub", "U-C-CSMN").build();

        AsmLine initial = fixture.moderation().listLines(jwt, "RUN-HAPPY", null, 1, 50).lines().get(0);
        assertThat(initial.fertCode()).isEqualTo("FERT-HD-1");
        assertThat(initial.submittedGrand()).isEqualByComparingTo("40");
        assertThat(initial.currentGrand()).isEqualByComparingTo("40");
        assertThat(initial.overridden()).isFalse();
        assertThat(initial.open()).isFalse();
        assertThat(fixture.dealerFacts()).extracting(FactPlanning::getValue)
            .containsExactly(BigDecimal.valueOf(6), BigDecimal.valueOf(4), BigDecimal.valueOf(3), BigDecimal.valueOf(5),
                BigDecimal.valueOf(4), BigDecimal.valueOf(6), BigDecimal.valueOf(7), BigDecimal.valueOf(5));
        assertThat(fixture.referenceFacts()).allSatisfy(fact ->
                assertThat(fact.getValue()).isEqualByComparingTo("40"));

        AsmLine overridden = fixture.moderation().updateOverride(jwt, "RUN-HAPPY", "FERT-HD-1", "\"v0\"",
                new OverrideRequest(Map.of("W1", 12), null));
        assertThat(overridden.currentGrand()).isEqualByComparingTo("42");
        assertThat(overridden.overridden()).isTrue();
        assertThat(overridden.open()).isFalse();
        assertThat(fixture.csmFacts()).hasSize(1);
        assertThat(fixture.csmFacts().get(0).getDim2Member()).isEqualTo("D-CSM-N");
        assertThat(fixture.dealerFacts()).extracting(FactPlanning::getValue)
            .containsExactly(BigDecimal.valueOf(6), BigDecimal.valueOf(4), BigDecimal.valueOf(3), BigDecimal.valueOf(5),
                BigDecimal.valueOf(4), BigDecimal.valueOf(6), BigDecimal.valueOf(7), BigDecimal.valueOf(5));

        AsmLine cleared = fixture.moderation().clearOverride(jwt, "RUN-HAPPY", "FERT-HD-1",
                "\"v" + overridden.version() + "\"");
        assertThat(cleared.currentGrand()).isEqualByComparingTo("40");
        assertThat(cleared.overridden()).isFalse();
        assertThat(fixture.csmFacts()).isEmpty();

        SubmissionResponse submitted = fixture.submissions().submit(jwt, "RUN-HAPPY");
        assertThat(submitted.status()).isEqualTo("SUBMITTED");
        assertThat(fixture.context().task().getStatus()).isEqualTo(TaskStatus.SUBMITTED);
        SubmissionResponse reopened = fixture.submissions().reopen(jwt, "RUN-HAPPY");
        assertThat(reopened.status()).isEqualTo("IN_PROGRESS");
        assertThat(fixture.context().task().getStatus()).isEqualTo(TaskStatus.OPEN);
    }

    @Test
    void deviationBeyondToleranceRequiresAReason() {
        Fixture withoutReasonFixture = fixture();
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").claim("sub", "U-C-CSMN").build();

        AsmLine withoutReason = withoutReasonFixture.moderation().updateOverride(jwt, "RUN-HAPPY", "FERT-HD-1", "\"v0\"",
                new OverrideRequest(Map.of("W1", 20), null));

        assertThat(withoutReason.submittedGrand()).isEqualByComparingTo("40");
        assertThat(withoutReason.currentGrand()).isEqualByComparingTo("50");
        assertThat(withoutReason.reasonRequired()).isTrue();
        assertThat(withoutReason.open()).isTrue();

        Fixture withReasonFixture = fixture();
        AsmLine withReason = withReasonFixture.moderation().updateOverride(jwt, "RUN-HAPPY", "FERT-HD-1", "\"v0\"",
                new OverrideRequest(Map.of("W1", 20), TextNode.valueOf("Demand exception approved")));

        assertThat(withReason.reason()).isEqualTo("Demand exception approved");
        assertThat(withReason.reasonRequired()).isFalse();
        assertThat(withReason.open()).isFalse();
    }

    @Test
    void deviationJustAboveToleranceRequiresAReasonWithoutRounding() {
        Fixture fixture = fixture();
        int[] submittedValues = {5, 3, 3, 3, 4, 4, 3, 4};
        for (int index = 0; index < submittedValues.length; index++) {
            fixture.dealerFacts().get(index).setValue(BigDecimal.valueOf(submittedValues[index]));
        }
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").claim("sub", "U-C-CSMN").build();

        AsmLine line = fixture.moderation().updateOverride(jwt, "RUN-HAPPY", "FERT-HD-1", "\"v0\"",
                new OverrideRequest(Map.of("W1", 12), null));

        assertThat(line.submittedGrand()).isEqualByComparingTo("29");
        assertThat(line.currentGrand()).isEqualByComparingTo("32");
        assertThat(line.reasonRequired()).isTrue();
    }

    private static Fixture fixture() {
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", null, null);
        DimensionMember vertical = member("P-VERT-HD", "VERTICAL", "HD", null);
        DimensionMember hdFert = member("FERT-HD-1", "FERT", "P-VERT-HD",
                "{\"sub_vertical\":\"HCV\",\"model_code\":\"N2\",\"product_type\":\"Pro 6016\",\"tonnage\":\"16 TON\",\"fuel\":\"DIESEL\",\"ac\":\"NON AC\"}");
        DimensionMember lmdFert = member("FERT-LMD-1", "FERT", "P-VERT-LMD", null);
        DimensionMember dealerOne = member("D-DEALER-1", "DEALER", "D-CSM-N", null);
        DimensionMember dealerTwo = member("D-DEALER-2", "DEALER", "D-CSM-N", null);
        WorkflowRun run = new WorkflowRun();
        run.setWorkflowRunId("RUN-HAPPY");
        run.setScenario("SC-BASE");
        run.setTenant("VECV");
        run.setStatus(RunStatus.OPEN);
        WorkflowTask task = new WorkflowTask();
        task.setTaskId("TK-CSM-N");
        task.setStatus(TaskStatus.OPEN);
        task.setCutoffDate(LocalDate.of(2099, 12, 31));
        List<TimeBucket> buckets = new ArrayList<>();
        for (int sequence = 1; sequence <= 6; sequence++) {
            TimeBucket bucket = new TimeBucket();
            bucket.setPeriod("P" + sequence);
            bucket.setSequenceNo(sequence);
            buckets.add(bucket);
        }
        AsmCycleContext context = new AsmCycleContext(cluster, vertical, run, task, buckets, Map.of(),
                Instant.parse("2099-12-31T23:59:59Z"), true,
                List.of(dealerOne, dealerTwo), List.of(dealerOne.getMemberId(), dealerTwo.getMemberId()));

        List<FactPlanning> dealerFacts = new ArrayList<>();
        int[][] submissions = {{6, 4, 3, 5, 0, 0}, {4, 6, 7, 5, 0, 0}};
        String[] dealerIds = {dealerOne.getMemberId(), dealerTwo.getMemberId()};
        for (int dealer = 0; dealer < submissions.length; dealer++) {
            for (int period = 0; period < submissions[dealer].length; period++) {
                if (submissions[dealer][period] > 0) {
                    dealerFacts.add(fact(AsmModerationService.MEASURE_DEALER_INDENT, "FERT-HD-1",
                            dealerIds[dealer], "P" + (period + 1), submissions[dealer][period]));
                }
            }
        }
        List<FactPlanning> referenceFacts = List.of(
                fact("Offtake", "FERT-HD-1", "D-CSM-N", "P-AVG-3M", 40),
                fact("AnnualBusinessPlan", "FERT-HD-1", "D-CSM-N", "P-ABP", 40));
        List<FactPlanning> csmFacts = new ArrayList<>();
        Map<String, AuditLogStateStore.State> states = new HashMap<>();
        AtomicLong stateVersion = new AtomicLong();

        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        PlanningCombinationRepository combinations = mock(PlanningCombinationRepository.class);
        FactPlanningRepository facts = mock(FactPlanningRepository.class);
        AuditLogStateStore lineStates = mock(AuditLogStateStore.class);
        WorkflowTaskRepository tasks = mock(WorkflowTaskRepository.class);
        when(contexts.resolve(any(), eq("RUN-HAPPY"))).thenReturn(context);
        when(contexts.resolveForWrite(any(), eq("RUN-HAPPY"))).thenReturn(context);
        when(combinations.findByDim2Member(dealerOne.getMemberId())).thenReturn(List.of(
                combination("FERT-HD-1", dealerOne.getMemberId()),
                combination("FERT-LMD-1", dealerOne.getMemberId())));
        when(combinations.findByDim2Member(dealerTwo.getMemberId()))
                .thenReturn(List.of(combination("FERT-HD-1", dealerTwo.getMemberId())));
        when(members.findByMemberId("FERT-HD-1")).thenReturn(Optional.of(hdFert));
        when(members.findByMemberId("FERT-LMD-1")).thenReturn(Optional.of(lmdFert));
        when(facts.findByWorkflowRunAndMeasure("RUN-HAPPY", AsmModerationService.MEASURE_DEALER_INDENT))
                .thenReturn(dealerFacts);
        when(facts.findByWorkflowRunAndMeasure("RUN-HAPPY", AsmModerationService.MEASURE_CSM_INDENT))
                .thenReturn(csmFacts);
        when(facts.findByWorkflowRunAndMeasureAndPeriodAndDim1MemberAndDim2Member(
                "RUN-HAPPY", AsmModerationService.MEASURE_CSM_INDENT, "P1", "FERT-HD-1", "D-CSM-N"))
                .thenAnswer(invocation -> csmFacts.stream().filter(fact -> "P1".equals(fact.getPeriod())).findFirst());
        when(facts.saveAndFlush(any(FactPlanning.class))).thenAnswer(invocation -> {
            FactPlanning saved = invocation.getArgument(0);
            if (!csmFacts.contains(saved)) {
                csmFacts.add(saved);
            }
            return saved;
        });
        doAnswer(invocation -> {
            csmFacts.remove(invocation.getArgument(0));
            return null;
        }).when(facts).delete(any(FactPlanning.class));
        when(lineStates.findLatestByFert(eq("RUN-HAPPY"), eq("D-CSM-N"), eq("P-VERT-HD"), any()))
            .thenAnswer(invocation -> states.isEmpty() ? Map.of() : Map.copyOf(states));
        when(lineStates.append(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
            .thenAnswer(invocation -> {
                String fertId = invocation.getArgument(3);
                AuditLogStateStore.State saved = new AuditLogStateStore.State(
                    stateVersion.incrementAndGet(), invocation.getArgument(9));
                states.put(fertId, saved);
                return saved;
            });
        when(tasks.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AsmModerationService moderation = new AsmModerationService(contexts, members, combinations, facts, lineStates, null);
        CsmSubmissionService submissionsService = new CsmSubmissionService(contexts, moderation, tasks);
        return new Fixture(context, moderation, submissionsService, dealerFacts, csmFacts, referenceFacts);
    }

    private static DimensionMember member(String id, String level, String parent, String attributes) {
        DimensionMember member = new DimensionMember();
        member.setMemberId(id);
        member.setLevel(level);
        member.setParent(parent);
        member.setCode(id);
        member.setName(id);
        member.setAttributes(attributes);
        member.setIsActive(true);
        return member;
    }

    private static PlanningCombination combination(String product, String dealer) {
        PlanningCombination combination = new PlanningCombination();
        combination.setDim1Member(product);
        combination.setDim2Member(dealer);
        combination.setStatus(CombinationStatus.ACTIVE);
        return combination;
    }

    private static FactPlanning fact(String measure, String product, String scope, String period, int value) {
        FactPlanning fact = new FactPlanning();
        fact.setFactId(measure + "-" + product + "-" + scope + "-" + period);
        fact.setTenant("VECV");
        fact.setWorkflowRun("RUN-HAPPY");
        fact.setScenario("SC-BASE");
        fact.setMeasure(measure);
        fact.setDim1Member(product);
        fact.setDim2Member(scope);
        fact.setPeriod(period);
        fact.setValue(BigDecimal.valueOf(value));
        return fact;
    }

    private record Fixture(AsmCycleContext context, AsmModerationService moderation,
                           CsmSubmissionService submissions, List<FactPlanning> dealerFacts,
                           List<FactPlanning> csmFacts,
                           List<FactPlanning> referenceFacts) {
    }
}
