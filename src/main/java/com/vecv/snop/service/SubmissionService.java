package com.vecv.snop.service;

import com.vecv.snop.api.dto.CycleDtos.CycleTotals;
import com.vecv.snop.api.dto.SubmissionDtos.SubmitPreview;
import com.vecv.snop.api.dto.SubmissionDtos.SubmitRequest;
import com.vecv.snop.api.dto.SubmissionDtos.SubmitResult;
import com.vecv.snop.api.dto.SubmissionDtos.SubmissionWarning;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.WorkflowTask;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.domain.enums.TaskStatus;
import com.vecv.snop.repository.WorkflowTaskRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubmissionService {

    private static final String OPERATOR_SUBMIT = "submitDealerIndent";

    private final CycleContextService contexts;
    private final IndentReadService read;
    private final WorkflowTaskRepository tasks;
    private final IdempotencyStore idempotency;

    public SubmissionService(CycleContextService contexts,
                             IndentReadService read,
                             WorkflowTaskRepository tasks,
                             IdempotencyStore idempotency) {
        this.contexts = contexts;
        this.read = read;
        this.tasks = tasks;
        this.idempotency = idempotency;
    }

    @Transactional(readOnly = true)
    public SubmitPreview preview(String dealerId, String cycleId) {
        CycleContext context = contexts.resolve(dealerId, cycleId);
        IndentReadService.LoadedCycle loaded = read.load(context);
        CycleTotals totals = read.totals(loaded);

        List<SubmissionWarning> warnings = new ArrayList<>();
        int blankLines = totals.blankLines() == null ? 0 : totals.blankLines();
        if (blankLines > 0) {
            warnings.add(new SubmissionWarning("LINES_WITHOUT_ENTRY",
                    blankLines + " lines have no entry. They go up as zero.", blankLines));
        }

        boolean submittable = context.run().getStatus() == RunStatus.OPEN
                && context.task().getStatus() == TaskStatus.OPEN
                && !Instant.now().isAfter(context.closesAt());
        String status;
        if (!submittable) {
            status = "BLOCKED";
        } else if (!warnings.isEmpty()) {
            status = "HAS_WARNINGS";
        } else {
            status = "READY";
        }

        return new SubmitPreview(
                status,
                loaded.lines().size(),
                totals,
                warnings,
                read.recipient(context),
                context.closesAt(),
                context.task().getTaskId(),
                versionOf(context.task().getVersion()));
    }

    @Transactional
    public SubmitResult submit(String dealerId, String cycleId, SubmitRequest request, String idempotencyKey) {
        SubmitResult replay = idempotency.replay(OPERATOR_SUBMIT, dealerId, cycleId, idempotencyKey,
                SubmitResult.class);
        if (replay != null) {
            return replay;
        }

        CycleContext context = contexts.resolve(dealerId, cycleId);
        WorkflowTask task = context.task();

        if (!Objects.equals(request.taskId(), task.getTaskId())) {
            throw ApiException.conflict("ERR_TASK_MISMATCH",
                    "Request taskId " + request.taskId() + " does not match dealer task " + task.getTaskId() + ".");
        }
        int actual = versionOf(task.getVersion());
        if (request.expectedVersion() != actual) {
            throw ApiException.conflict("ERR_VERSION_CONFLICT",
                    "Task " + task.getTaskId() + " is at version " + actual
                            + " but the request expected version " + request.expectedVersion() + ".");
        }
        if (task.getStatus() == TaskStatus.SUBMITTED) {
            throw ApiException.conflict("ERR_ALREADY_SUBMITTED",
                    "Task " + task.getTaskId() + " was already submitted at " + submittedAt(task) + ".");
        }
        if (context.run().getStatus() == RunStatus.CLOSED) {
            throw ApiException.conflict("ERR_CYCLE_CLOSED",
                    "Cycle " + context.cycleId() + " is closed. No further submissions are accepted.");
        }
        if (task.getStatus() != TaskStatus.OPEN) {
            throw ApiException.conflict("ERR_TASK_LOCKED",
                    "Task " + task.getTaskId() + " is locked (" + task.getStatus() + ").");
        }
        if (Instant.now().isAfter(context.closesAt())) {
            throw ApiException.conflict("ERR_WINDOW_CLOSED",
                    "The submission window closed at " + context.closesAt() + ".");
        }

        Instant submittedAt = Instant.now();
        task.setStatus(TaskStatus.SUBMITTED);
        task.setSubmittedAt(Instant.now());
        WorkflowTask saved = tasks.saveAndFlush(task);

        SubmitResult result = new SubmitResult(
                saved.getTaskId(),
                "SUBMITTED",
                submittedAt,
                read.recipient(context),
                context.closesAt());
        idempotency.remember(OPERATOR_SUBMIT, dealerId, cycleId, idempotencyKey, result);
        return result;
    }

    private static String submittedAt(WorkflowTask task) {
        return task.getSubmittedAt() == null ? "an earlier time" : task.getSubmittedAt().toString();
    }

    private static int versionOf(Integer version) {
        return version == null ? 0 : version;
    }
}
