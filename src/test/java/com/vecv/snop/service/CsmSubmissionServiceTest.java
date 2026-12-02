package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import com.vecv.snop.api.dto.AsmDtos.LinesResponse;
import com.vecv.snop.api.dto.AsmDtos.SubmissionResponse;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.WorkflowTask;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.domain.enums.TaskStatus;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.TimeBucketRepository;
import com.vecv.snop.repository.TimePeriodRepository;
import com.vecv.snop.repository.WorkflowTaskRepository;
import com.vecv.snop.repository.WorkflowRunRepository;
import com.vecv.snop.service.IdentityService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CsmSubmissionServiceTest {

    @Test
    void submitLocksTheClusterTaskWhenNoLinesRemainOpen() {
        AsmCycleContext context = context(TaskStatus.OPEN, Instant.parse("2099-12-31T23:59:59Z"));
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        WorkflowTaskRepository tasks = mock(WorkflowTaskRepository.class);
        AsmModerationService moderation = mock(AsmModerationService.class);
        when(contexts.resolveForWrite(any(), org.mockito.ArgumentMatchers.eq("RUN-1"))).thenReturn(context);
        when(moderation.listLines(any(), org.mockito.ArgumentMatchers.eq("RUN-1"), any(),
                org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.eq(500)))
                .thenReturn(lines(false));
        when(tasks.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CsmSubmissionService service = new CsmSubmissionService(contexts, moderation, tasks);
        SubmissionResponse response = service.submit(jwt(), "RUN-1");

        assertThat(response.status()).isEqualTo("SUBMITTED");
        assertThat(context.task().getStatus()).isEqualTo(TaskStatus.SUBMITTED);
        verify(tasks).saveAndFlush(context.task());
    }

    @Test
    void submitRejectsAnOpenLine() {
        AsmCycleContext context = context(TaskStatus.OPEN, Instant.parse("2099-12-31T23:59:59Z"));
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        WorkflowTaskRepository tasks = mock(WorkflowTaskRepository.class);
        AsmModerationService moderation = mock(AsmModerationService.class);
        when(contexts.resolveForWrite(any(), org.mockito.ArgumentMatchers.eq("RUN-1"))).thenReturn(context);
        when(moderation.listLines(any(), org.mockito.ArgumentMatchers.eq("RUN-1"), any(),
                org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.eq(500)))
                .thenReturn(lines(true));

        CsmSubmissionService service = new CsmSubmissionService(contexts, moderation, tasks);

        assertThatThrownBy(() -> service.submit(jwt(), "RUN-1"))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getErrorCode())
                .isEqualTo("ERR_OPEN_LINES_REMAIN");
    }

    @Test
    void submitChecksOpenLinesBeyondTheFirstPage() {
        AsmCycleContext context = context(TaskStatus.OPEN, Instant.parse("2099-12-31T23:59:59Z"));
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        WorkflowTaskRepository tasks = mock(WorkflowTaskRepository.class);
        AsmModerationService moderation = mock(AsmModerationService.class);
        when(contexts.resolveForWrite(any(), org.mockito.ArgumentMatchers.eq("RUN-1"))).thenReturn(context);
        when(moderation.listLines(any(), org.mockito.ArgumentMatchers.eq("RUN-1"), any(), anyInt(), anyInt()))
                .thenAnswer(invocation -> {
                    int page = invocation.getArgument(3);
                    return new LinesResponse("RUN-1", "D-CSM-N", "HD", "OPEN", null, true,
                            page, 500, 501, page == 1 ? List.of() : lines(true).lines());
                });

        CsmSubmissionService service = new CsmSubmissionService(contexts, moderation, tasks);

        assertThatThrownBy(() -> service.submit(jwt(), "RUN-1"))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getErrorCode())
                .isEqualTo("ERR_OPEN_LINES_REMAIN");
    }

    @Test
    void reopenIsRejectedAfterTheCutoff() {
        AsmCycleContext context = context(TaskStatus.SUBMITTED, Instant.parse("2020-01-01T00:00:00Z"));
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        WorkflowTaskRepository tasks = mock(WorkflowTaskRepository.class);
        AsmModerationService moderation = mock(AsmModerationService.class);
        when(contexts.resolveForWrite(any(), org.mockito.ArgumentMatchers.eq("RUN-1"))).thenReturn(context);
        doThrow(ApiException.conflict("ERR_WINDOW_CLOSED", "closed"))
                .when(contexts).requireOpenRunAndBeforeCutoff(context);

        CsmSubmissionService service = new CsmSubmissionService(contexts, moderation, tasks);

        assertThatThrownBy(() -> service.reopen(jwt(), "RUN-1"))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getErrorCode())
                .isEqualTo("ERR_WINDOW_CLOSED");
    }

    @Test
    void writesAreRejectedWhenTheRunIsCancelled() {
        CsmCycleContextService contexts = new CsmCycleContextService(
                mock(IdentityService.class), mock(DimensionMemberRepository.class),
                mock(WorkflowRunRepository.class), mock(WorkflowTaskRepository.class),
                mock(TimeBucketRepository.class), mock(TimePeriodRepository.class));
        AsmCycleContext context = context(TaskStatus.OPEN, Instant.parse("2099-12-31T23:59:59Z"));
        context.run().setStatus(RunStatus.CANCELLED);

        assertThatThrownBy(() -> contexts.requireWritable(context))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getErrorCode())
                .isEqualTo("ERR_CYCLE_NOT_OPEN");
    }

    private static LinesResponse lines(boolean hasOpenLine) {
        AsmLine line = new AsmLine("F-1", "Line", List.of(), BigDecimal.ZERO, BigDecimal.ZERO,
                false, null, 0L, hasOpenLine, hasOpenLine);
        return new LinesResponse("RUN-1", "D-CSM-N", "HD", "OPEN", null, true,
                1, 500, 1, List.of(line));
    }

    private static AsmCycleContext context(TaskStatus taskStatus, Instant closesAt) {
        DimensionMember cluster = new DimensionMember();
        cluster.setMemberId("D-CSM-N");
        DimensionMember vertical = new DimensionMember();
        vertical.setMemberId("P-VERT-HD");
        vertical.setCode("HD");
        WorkflowRun run = new WorkflowRun();
        run.setWorkflowRunId("RUN-1");
        run.setStatus(RunStatus.OPEN);
        WorkflowTask task = new WorkflowTask();
        task.setTaskId("TK-CSM-N");
        task.setStatus(taskStatus);
        task.setCutoffDate(LocalDate.of(2099, 12, 31));
        return new AsmCycleContext(cluster, vertical, run, task, List.of(), Map.of(), closesAt,
                taskStatus == TaskStatus.OPEN, List.of(), List.of());
    }

    private static Jwt jwt() {
        return Jwt.withTokenValue("test-token").header("alg", "none").claim("sub", "U-C-CSMN").build();
    }
}
