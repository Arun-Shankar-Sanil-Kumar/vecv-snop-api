package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.CycleResponse;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.TimePeriod;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.WorkflowTask;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.domain.enums.TaskStatus;
import com.vecv.snop.repository.WorkflowRunRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AsmCycleServiceTest {

    @Test
    void currentCycleSkipsRunsWithoutAssignedCsmTask() {
        WorkflowRun skippedRun = new WorkflowRun();
        skippedRun.setWorkflowRunId("RUN-NO-CSM");
        skippedRun.setStatus(RunStatus.OPEN);
        WorkflowRun run = new WorkflowRun();
        run.setWorkflowRunId("RUN-1");
        run.setCycleType("S&OP-1A");
        run.setStatus(RunStatus.OPEN);
        WorkflowTask task = new WorkflowTask();
        task.setTaskId("TK-CSM-N");
        task.setStatus(TaskStatus.OPEN);
        task.setCutoffDate(LocalDate.of(2026, 7, 16));
        DimensionMember cluster = new DimensionMember();
        cluster.setMemberId("D-CSM-N");
        DimensionMember vertical = new DimensionMember();
        vertical.setMemberId("P-VERT-HD");
        vertical.setCode("HD");
        TimeBucket bucket = new TimeBucket();
        bucket.setPeriod("P-JUL-1");
        bucket.setSequenceNo(1);
        TimePeriod period = new TimePeriod();
        period.setPeriodId("P-JUL-1");
        period.setCalendarYear(2026);
        period.setCalendarMonth(7);
        AsmCycleContext context = new AsmCycleContext(cluster, vertical, run, task, List.of(bucket),
                Map.of("P-JUL-1", period), Instant.parse("2026-07-16T18:29:59.999Z"),
                true, List.of(), List.of());
        WorkflowRunRepository runs = mock(WorkflowRunRepository.class);
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        when(runs.findByStatusOrderByStartedAtDesc(RunStatus.OPEN)).thenReturn(List.of(skippedRun, run));
        when(contexts.resolveForCycleScan(any(), org.mockito.ArgumentMatchers.eq("RUN-NO-CSM")))
            .thenReturn(java.util.Optional.empty());
        when(contexts.resolveForCycleScan(any(), org.mockito.ArgumentMatchers.eq("RUN-1")))
            .thenReturn(java.util.Optional.of(context));

        CycleResponse response = new AsmCycleService(runs, contexts, 12).current(jwt());

        assertThat(response.cycleId()).isEqualTo("RUN-1");
        assertThat(response.label()).isEqualTo("S&OP-1A");
        assertThat(response.planningMonth()).isEqualTo("2026-07");
        assertThat(response.periods()).containsExactly("W1", "W2", "W3", "W4", "AUG", "SEP");
        assertThat(response.closesAt()).isEqualTo(context.closesAt());
        assertThat(response.tolerancePct()).isEqualTo(12);
    }

    @Test
    void currentCycleControllerReturnsTheResolvedCycle() {
        AsmCycleService cycles = mock(AsmCycleService.class);
        CycleResponse response = new CycleResponse("RUN-1", "Monthly", "AUG-2026",
                List.of("W1"), null, "OPEN", 10);
        when(cycles.current(any())).thenReturn(response);

        assertThat(new com.vecv.snop.api.AsmCycleController(cycles).current(jwt())).isSameAs(response);
    }

    private static Jwt jwt() {
        return Jwt.withTokenValue("token").header("alg", "none").claim("sub", "U-C-CSMN").build();
    }
}
