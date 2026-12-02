package com.vecv.snop.api;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import com.vecv.snop.api.dto.AsmDtos.LineFilters;
import com.vecv.snop.api.dto.AsmDtos.LinesResponse;
import com.vecv.snop.api.dto.AsmDtos.OverrideRequest;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.api.error.StaleAsmWriteException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.WorkflowTask;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.domain.enums.TaskStatus;
import com.vecv.snop.repository.AuditLogStateStore;
import com.vecv.snop.service.AsmCycleContext;
import com.vecv.snop.service.AsmModerationService;
import com.vecv.snop.service.CsmCycleContextService;
import com.vecv.snop.service.CsmSubmissionService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AsmModerationControllerTest {

    @Test
    void overrideResponseReturnsTheUpdatedLineEtag() {
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        AsmModerationService moderation = mock(AsmModerationService.class);
        CsmSubmissionService submissions = mock(CsmSubmissionService.class);
        AsmCycleContext context = context();
        when(contexts.resolve(any(), eq("RUN-1"))).thenReturn(context);
        AsmLine line = line(4);
        when(moderation.updateOverride(any(), eq("RUN-1"), eq("F-1"), eq("\"v3\""), any()))
                .thenReturn(line);

        AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);
        var response = controller.putOverride(jwt(), "RUN-1", "F-1", "\"v3\"",
                new OverrideRequest(Map.of("W1", 12), null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getETag()).isEqualTo("\"v4\"");
        assertThat(response.getBody()).isSameAs(line);
    }

    @Test
    void listRejectsARequestedVerticalDifferentFromTheAssignedVertical() {
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        AsmModerationService moderation = mock(AsmModerationService.class);
        CsmSubmissionService submissions = mock(CsmSubmissionService.class);
        when(contexts.resolve(any(), eq("RUN-1"))).thenReturn(context());
        AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);

        assertThatThrownBy(() -> controller.listLines(jwt(), "RUN-1", "LMD", null,
            null, null, null, null, null, null, null, null, null, null, 1, 50))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

            @Test
            void listPassesFacetFiltersToModerationService() {
            CsmCycleContextService contexts = mock(CsmCycleContextService.class);
            AsmModerationService moderation = mock(AsmModerationService.class);
            CsmSubmissionService submissions = mock(CsmSubmissionService.class);
            when(contexts.resolve(any(), eq("RUN-1"))).thenReturn(context());
            LinesResponse expected = new LinesResponse("RUN-1", "D-CSM-N", "HD", "OPEN",
                Instant.parse("2099-12-31T23:59:59Z"), true, 1, 50, 1, List.of(line(0)));
            when(moderation.listLines(any(), eq("RUN-1"), eq("Pro"), any(LineFilters.class), eq(1), eq(50)))
                .thenReturn(expected);
            AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);

            var response = controller.listLines(jwt(), "RUN-1", "HD", "Pro", List.of("HCV"), List.of("F-1"),
                List.of("R"), List.of("Pro 6028"), List.of("10T"), List.of("Diesel"), List.of("AC"),
                List.of("noentry"), List.of("DEALER-1"), "ANY", 1, 50);

            assertThat(response).isSameAs(expected);
            verify(moderation).listLines(any(), eq("RUN-1"), eq("Pro"),
                eq(new LineFilters(List.of("HCV"), List.of("F-1"), List.of("R"), List.of("Pro 6028"),
                        List.of("10T"), List.of("Diesel"), List.of("AC"), List.of("noentry"),
                        List.of("DEALER-1"), "ANY")), eq(1), eq(50));
            }

            @Test
            void staleOverrideReturnsTheCurrentLineAndEtag() {
            CsmCycleContextService contexts = mock(CsmCycleContextService.class);
            AsmModerationService moderation = mock(AsmModerationService.class);
            CsmSubmissionService submissions = mock(CsmSubmissionService.class);
            AsmLine current = line(4);
            when(moderation.updateOverride(any(), eq("RUN-1"), eq("F-1"), eq("\"v3\""), any()))
                .thenThrow(new StaleAsmWriteException(current));
            AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);

            var response = controller.putOverride(jwt(), "RUN-1", "F-1", "\"v3\"",
                new OverrideRequest(Map.of("W1", 12), null));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_FAILED);
            assertThat(response.getHeaders().getETag()).isEqualTo("\"v4\"");
            assertThat(response.getBody()).isSameAs(current);
            }

            @Test
            void optimisticLockConflictReturnsLatestLineAndEtag() {
            CsmCycleContextService contexts = mock(CsmCycleContextService.class);
            AsmModerationService moderation = mock(AsmModerationService.class);
            CsmSubmissionService submissions = mock(CsmSubmissionService.class);
            AsmLine current = line(5);
            when(moderation.updateOverride(any(), eq("RUN-1"), eq("F-1"), eq("\"v3\""), any()))
                .thenThrow(new ObjectOptimisticLockingFailureException(AuditLogStateStore.class, "F-1"));
            when(moderation.listLines(any(), eq("RUN-1"), eq("F-1"), eq(1), eq(500)))
                .thenReturn(new LinesResponse("RUN-1", "D-CSM-N", "HD", "OPEN",
                    Instant.parse("2099-12-31T23:59:59Z"), true, 1, 500, 1, List.of(current)));
            AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);

            var response = controller.putOverride(jwt(), "RUN-1", "F-1", "\"v3\"",
                new OverrideRequest(Map.of("W1", 12), null));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_FAILED);
            assertThat(response.getHeaders().getETag()).isEqualTo("\"v5\"");
            assertThat(response.getBody()).isSameAs(current);
            }

            @Test
            void integrityConflictIsPropagated() {
            CsmCycleContextService contexts = mock(CsmCycleContextService.class);
            AsmModerationService moderation = mock(AsmModerationService.class);
            CsmSubmissionService submissions = mock(CsmSubmissionService.class);
            when(moderation.updateOverride(any(), eq("RUN-1"), eq("F-1"), eq("\"v3\""), any()))
                .thenThrow(new DataIntegrityViolationException("audit log insert failed"));
            AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);

            assertThatThrownBy(() -> controller.putOverride(jwt(), "RUN-1", "F-1", "\"v3\"",
                new OverrideRequest(Map.of("W1", 12), null)))
                .isInstanceOf(DataIntegrityViolationException.class);
            }

        @Test
        void clearOptimisticLockConflictReturnsLatestLineAndEtag() {
            CsmCycleContextService contexts = mock(CsmCycleContextService.class);
            AsmModerationService moderation = mock(AsmModerationService.class);
            CsmSubmissionService submissions = mock(CsmSubmissionService.class);
            AsmLine current = line(5);
            when(moderation.clearOverride(any(), eq("RUN-1"), eq("F-1"), eq("\"v3\"")))
                    .thenThrow(new ObjectOptimisticLockingFailureException(AuditLogStateStore.class, "F-1"));
            when(moderation.listLines(any(), eq("RUN-1"), eq("F-1"), eq(1), eq(500)))
                    .thenReturn(new LinesResponse("RUN-1", "D-CSM-N", "HD", "OPEN",
                            Instant.parse("2099-12-31T23:59:59Z"), true, 1, 500, 1, List.of(current)));
            AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);

            var response = controller.clearOverride(jwt(), "RUN-1", "F-1", "\"v3\"");

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_FAILED);
            assertThat(response.getHeaders().getETag()).isEqualTo("\"v5\"");
            assertThat(response.getBody()).isSameAs(current);
        }

            @Test
            void integrityConflictWithoutNewerLineIsRethrown() {
            CsmCycleContextService contexts = mock(CsmCycleContextService.class);
            AsmModerationService moderation = mock(AsmModerationService.class);
            CsmSubmissionService submissions = mock(CsmSubmissionService.class);
            DataIntegrityViolationException conflict = new DataIntegrityViolationException("unrelated constraint");
            when(moderation.updateOverride(any(), eq("RUN-1"), eq("F-1"), eq("\"v3\""), any()))
                .thenThrow(conflict);
            when(moderation.listLines(any(), eq("RUN-1"), eq("F-1"), eq(1), eq(500)))
                .thenReturn(new LinesResponse("RUN-1", "D-CSM-N", "HD", "OPEN",
                    Instant.parse("2099-12-31T23:59:59Z"), true, 1, 500, 1, List.of(line(5))));
            AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);

            assertThatThrownBy(() -> controller.putOverride(jwt(), "RUN-1", "F-1", "\"v3\"",
                new OverrideRequest(Map.of("W1", 12), null))).isSameAs(conflict);
            }

    @Test
    void overrideDtoRejectsFractionalQuantities() {
        assertThatThrownBy(() -> new com.fasterxml.jackson.databind.ObjectMapper().readValue(
                "{\"values\":{\"W1\":12.9}}", OverrideRequest.class))
                .isInstanceOf(com.fasterxml.jackson.core.JsonProcessingException.class);
    }

        @Test
        void summaryDelegatesToSubmissionService() {
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        AsmModerationService moderation = mock(AsmModerationService.class);
        CsmSubmissionService submissions = mock(CsmSubmissionService.class);
        com.vecv.snop.api.dto.AsmDtos.SummaryResponse summary =
            new com.vecv.snop.api.dto.AsmDtos.SummaryResponse(
                "RUN-1", "D-CSM-N", "HD", "OPEN", null, 2, 1, 3, 0);
        when(submissions.summary(any(), eq("RUN-1"))).thenReturn(summary);
        AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);

        assertThat(controller.summary(jwt(), "RUN-1")).isSameAs(summary);
        }

        @Test
        void submitAndReopenRequireAndPassAssignedVertical() {
        CsmCycleContextService contexts = mock(CsmCycleContextService.class);
        AsmModerationService moderation = mock(AsmModerationService.class);
        CsmSubmissionService submissions = mock(CsmSubmissionService.class);
        when(contexts.resolve(any(), eq("RUN-1"))).thenReturn(context());
        com.vecv.snop.api.dto.AsmDtos.SubmissionResponse submitted =
            new com.vecv.snop.api.dto.AsmDtos.SubmissionResponse("TK-CSM-N", "SUBMITTED", null, null, 0);
        com.vecv.snop.api.dto.AsmDtos.SubmissionResponse reopened =
            new com.vecv.snop.api.dto.AsmDtos.SubmissionResponse("TK-CSM-N", "IN_PROGRESS", null, null, 0);
        when(submissions.submit(any(), eq("RUN-1"))).thenReturn(submitted);
        when(submissions.reopen(any(), eq("RUN-1"))).thenReturn(reopened);
        AsmModerationController controller = new AsmModerationController(contexts, moderation, submissions);
        com.vecv.snop.api.dto.AsmDtos.VerticalRequest request =
            new com.vecv.snop.api.dto.AsmDtos.VerticalRequest("HD");

        assertThat(controller.submit(jwt(), "RUN-1", request)).isSameAs(submitted);
        assertThat(controller.reopen(jwt(), "RUN-1", request)).isSameAs(reopened);
        verify(submissions).submit(any(), eq("RUN-1"));
        verify(submissions).reopen(any(), eq("RUN-1"));
        }

        private static AsmLine line(int version) {
        return new AsmLine("F-1", "Line", List.of(), BigDecimal.ZERO, BigDecimal.ZERO,
                false, null, (long) version, false, false);
    }

    private static AsmCycleContext context() {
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
        task.setStatus(TaskStatus.OPEN);
        return new AsmCycleContext(cluster, vertical, run, task, List.of(), Map.of(),
                Instant.parse("2099-12-31T23:59:59Z"), true, List.of(), List.of());
    }

    private static Jwt jwt() {
        return Jwt.withTokenValue("test-token").header("alg", "none").claim("sub", "U-C-CSMN").build();
    }
}
