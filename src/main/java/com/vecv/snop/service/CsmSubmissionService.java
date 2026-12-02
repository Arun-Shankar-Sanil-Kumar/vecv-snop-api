package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import com.vecv.snop.api.dto.AsmDtos.LinesResponse;
import com.vecv.snop.api.dto.AsmDtos.SubmissionResponse;
import com.vecv.snop.api.dto.AsmDtos.SummaryResponse;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.WorkflowTask;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.domain.enums.TaskStatus;
import com.vecv.snop.repository.WorkflowTaskRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CsmSubmissionService {

    private final CsmCycleContextService contexts;
    private final AsmModerationService moderation;
    private final WorkflowTaskRepository tasks;

    public CsmSubmissionService(CsmCycleContextService contexts,
                                AsmModerationService moderation,
                                WorkflowTaskRepository tasks) {
        this.contexts = contexts;
        this.moderation = moderation;
        this.tasks = tasks;
    }

    @Transactional(readOnly = true)
    public SummaryResponse summary(Jwt jwt, String cycleId) {
        AsmCycleContext context = contexts.resolve(jwt, cycleId);
        List<AsmLine> lines = allLines(jwt, cycleId);
        int openLines = (int) lines.stream().filter(AsmLine::open).count();
        return new SummaryResponse(cycleId, context.clusterId(), context.vertical().getCode(),
                context.task().getStatus().name(), context.closesAt(), context.dealers().size(),
            context.submittedDealerIds().size(), lines.size(), openLines);
    }

    @Transactional
    public SubmissionResponse submit(Jwt jwt, String cycleId) {
        AsmCycleContext context = contexts.resolveForWrite(jwt, cycleId);
        contexts.requireWritable(context);
        List<AsmLine> lines = allLines(jwt, cycleId);
        int openLines = (int) lines.stream().filter(AsmLine::open).count();
        if (openLines > 0) {
            throw ApiException.unprocessable("ERR_OPEN_LINES_REMAIN",
                    openLines + " lines still need a decision before submission.");
        }
        WorkflowTask task = context.task();
        Instant submittedAt = Instant.now();
        task.setStatus(TaskStatus.SUBMITTED);
        task.setSubmittedAt(submittedAt);
        WorkflowTask saved = tasks.saveAndFlush(task);
        return new SubmissionResponse(saved.getTaskId(), "SUBMITTED", submittedAt, context.closesAt(), 0);
    }

    @Transactional
    public SubmissionResponse reopen(Jwt jwt, String cycleId) {
        AsmCycleContext context = contexts.resolveForWrite(jwt, cycleId);
        contexts.requireOpenRunAndBeforeCutoff(context);
        WorkflowTask task = context.task();
        if (task.getStatus() != TaskStatus.SUBMITTED) {
            throw ApiException.conflict("ERR_TASK_NOT_SUBMITTED", "Only a submitted CSM task can be reopened.");
        }
        task.setStatus(TaskStatus.OPEN);
        task.setSubmittedAt(null);
        WorkflowTask saved = tasks.saveAndFlush(task);
        return new SubmissionResponse(saved.getTaskId(), "IN_PROGRESS", null, context.closesAt(), 0);
    }

    private List<AsmLine> allLines(Jwt jwt, String cycleId) {
        LinesResponse firstPage = moderation.listLines(jwt, cycleId, null, 1, 500);
        List<AsmLine> all = new ArrayList<>(firstPage.lines());
        long expectedTotal = firstPage.total();
        int page = 2;
        while (all.size() < expectedTotal) {
            LinesResponse nextPage = moderation.listLines(jwt, cycleId, null, page++, 500);
            if (nextPage.lines().isEmpty()) {
                throw ApiException.conflict("ERR_LINES_INCOMPLETE",
                        "The full vertical could not be loaded; retry before submitting.");
            }
            expectedTotal = nextPage.total();
            all.addAll(nextPage.lines());
        }
        return List.copyOf(all);
    }
}
