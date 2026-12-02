package com.vecv.snop.service;

import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.TimePeriod;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.WorkflowTask;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.domain.enums.TaskStatus;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.TimeBucketRepository;
import com.vecv.snop.repository.TimePeriodRepository;
import com.vecv.snop.repository.WorkflowRunRepository;
import com.vecv.snop.repository.WorkflowTaskRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class CycleContextService {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");
    public static final String DEALER_TASK_SCOPE = "Dealer";

    private final DimensionMemberRepository dimensionMembers;
    private final WorkflowRunRepository workflowRuns;
    private final WorkflowTaskRepository workflowTasks;
    private final TimeBucketRepository timeBuckets;
    private final TimePeriodRepository timePeriods;

    public CycleContextService(DimensionMemberRepository dimensionMembers,
                               WorkflowRunRepository workflowRuns,
                               WorkflowTaskRepository workflowTasks,
                               TimeBucketRepository timeBuckets,
                               TimePeriodRepository timePeriods) {
        this.dimensionMembers = dimensionMembers;
        this.workflowRuns = workflowRuns;
        this.workflowTasks = workflowTasks;
        this.timeBuckets = timeBuckets;
        this.timePeriods = timePeriods;
    }

    public CycleContext resolve(String dealerId, String cycleId) {
        DimensionMember dealer = dimensionMembers.findByMemberId(dealerId)
                .orElseThrow(() -> ApiException.notFound("ERR_DEALER_NOT_FOUND",
                        "No dealer member exists with id " + dealerId + "."));
        if (Boolean.FALSE.equals(dealer.getIsActive())) {
            throw ApiException.notFound("ERR_DEALER_INACTIVE", "Dealer " + dealerId + " is not active.");
        }
        WorkflowRun run = workflowRuns.findByWorkflowRunId(cycleId)
                .orElseThrow(() -> ApiException.notFound("ERR_CYCLE_NOT_FOUND",
                        "No cycle (workflow run) exists with id " + cycleId + "."));
        WorkflowTask task = workflowTasks
                .findFirstByWorkflowRunAndScopeDim1MemberAndTaskScopeLevelOrderByIdAsc(cycleId, dealerId, DEALER_TASK_SCOPE)
                .orElseThrow(() -> ApiException.notFound("ERR_TASK_NOT_FOUND",
                        "Dealer " + dealerId + " has no workflow task in cycle " + cycleId + "."));
        List<TimeBucket> buckets = timeBuckets.findByWorkflowRunOrderBySequenceNoAsc(cycleId);
        Map<String, TimePeriod> periods = new LinkedHashMap<>();
        for (TimeBucket bucket : buckets) {
            timePeriods.findByPeriodId(bucket.getPeriod()).ifPresent(period -> periods.put(period.getPeriodId(), period));
        }
        Instant closesAt = endOfDay(task.getCutoffDate());
        boolean writable = run.getStatus() == RunStatus.OPEN
                && task.getStatus() == TaskStatus.OPEN
                && !Instant.now().isAfter(closesAt);
        return new CycleContext(dealerId, dealer, run, task, buckets, periods, closesAt, writable);
    }

    public void requireWritable(CycleContext context) {
        if (context.run().getStatus() == RunStatus.CLOSED) {
            throw ApiException.conflict("ERR_CYCLE_CLOSED",
                    "Cycle " + context.cycleId() + " is closed. No further edits are accepted.");
        }
        if (context.task().getStatus() == TaskStatus.SUBMITTED) {
            throw ApiException.conflict("ERR_TASK_SUBMITTED",
                    "Task " + context.task().getTaskId() + " is already submitted.");
        }
        if (context.task().getStatus() != TaskStatus.OPEN) {
            throw ApiException.conflict("ERR_TASK_LOCKED",
                    "Task " + context.task().getTaskId() + " is locked (" + context.task().getStatus() + ").");
        }
        if (Instant.now().isAfter(context.closesAt())) {
            throw ApiException.conflict("ERR_WINDOW_CLOSED",
                    "The edit window closed at " + context.closesAt() + ".");
        }
    }

    public static Instant endOfDay(LocalDate date) {
        if (date == null) {
            return Instant.now().plusSeconds(3600);
        }
        return date.atTime(LocalTime.MAX).atZone(BUSINESS_ZONE).toInstant();
    }
}
