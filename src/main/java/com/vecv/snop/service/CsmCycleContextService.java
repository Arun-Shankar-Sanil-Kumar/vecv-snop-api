package com.vecv.snop.service;

import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.TimePeriod;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.WorkflowTask;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.domain.enums.TaskStatus;
import org.springframework.data.domain.PageRequest;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.TimeBucketRepository;
import com.vecv.snop.repository.TimePeriodRepository;
import com.vecv.snop.repository.WorkflowRunRepository;
import com.vecv.snop.repository.WorkflowTaskRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.oauth2.jwt.Jwt;

@Service
public class CsmCycleContextService {

    private static final String CLUSTER_TASK_SCOPE = "Cluster";
    private static final String CSM_WORKFLOW_STEP = "DS-2";

    private final IdentityService identities;
    private final DimensionMemberRepository dimensionMembers;
    private final WorkflowRunRepository workflowRuns;
    private final WorkflowTaskRepository workflowTasks;
    private final TimeBucketRepository timeBuckets;
    private final TimePeriodRepository timePeriods;

    public CsmCycleContextService(IdentityService identities,
                                  DimensionMemberRepository dimensionMembers,
                                  WorkflowRunRepository workflowRuns,
                                  WorkflowTaskRepository workflowTasks,
                                  TimeBucketRepository timeBuckets,
                                  TimePeriodRepository timePeriods) {
        this.identities = identities;
        this.dimensionMembers = dimensionMembers;
        this.workflowRuns = workflowRuns;
        this.workflowTasks = workflowTasks;
        this.timeBuckets = timeBuckets;
        this.timePeriods = timePeriods;
    }

    @Transactional(readOnly = true)
    public AsmCycleContext resolve(Jwt jwt, String cycleId) {
        return resolve(jwt, cycleId, false);
    }

    @Transactional
    public AsmCycleContext resolveForWrite(Jwt jwt, String cycleId) {
        return resolve(jwt, cycleId, true);
    }

    private AsmCycleContext resolve(Jwt jwt, String cycleId, boolean lockForWrite) {
        IdentityService.AsmScope scope = identities.asmScope(jwt);
        DimensionMember cluster = dimensionMembers.findByMemberId(scope.clusterMemberId())
                .orElseThrow(() -> ApiException.notFound("ERR_CLUSTER_NOT_FOUND", "The assigned cluster no longer exists."));
        DimensionMember vertical = dimensionMembers.findByMemberId(scope.verticalMemberId())
                .orElseThrow(() -> ApiException.notFound("ERR_VERTICAL_NOT_FOUND", "The assigned vertical no longer exists."));
        WorkflowRun run = (lockForWrite ? workflowRuns.findLockedByWorkflowRunId(cycleId)
                : workflowRuns.findByWorkflowRunId(cycleId))
                .orElseThrow(() -> ApiException.notFound("ERR_CYCLE_NOT_FOUND", "No cycle exists with id " + cycleId + "."));
        WorkflowTask task = (lockForWrite
                ? workflowTasks.findLockedByWorkflowRunAndScopeDim1MemberAndTaskScopeLevel(
                        cycleId, cluster.getMemberId(), CLUSTER_TASK_SCOPE, PageRequest.of(0, 1)).stream().findFirst()
                : workflowTasks.findFirstByWorkflowRunAndScopeDim1MemberAndTaskScopeLevelOrderByIdAsc(
                        cycleId, cluster.getMemberId(), CLUSTER_TASK_SCOPE))
                .filter(candidate -> CSM_WORKFLOW_STEP.equals(candidate.getWorkflowStep()))
                .orElseThrow(() -> ApiException.notFound("ERR_TASK_NOT_FOUND",
                        "The assigned cluster has no CSM task in cycle " + cycleId + "."));

        List<DimensionMember> dealers = dimensionMembers.findByParentAndLevel(cluster.getMemberId(), "DEALER").stream()
                .filter(member -> !Boolean.FALSE.equals(member.getIsActive()))
                .toList();
        Set<String> dealerIds = dealers.stream().map(DimensionMember::getMemberId).collect(Collectors.toSet());
        List<String> submittedDealers = workflowTasks.findByWorkflowRun(cycleId).stream()
                .filter(candidate -> "Dealer".equals(candidate.getTaskScopeLevel()))
                .filter(candidate -> candidate.getStatus() == TaskStatus.SUBMITTED)
                .map(WorkflowTask::getScopeDim1Member)
                .filter(dealerIds::contains)
                .distinct()
                .toList();

        List<TimeBucket> buckets = timeBuckets.findByWorkflowRunOrderBySequenceNoAsc(cycleId);
        Map<String, TimePeriod> periods = new LinkedHashMap<>();
        for (TimeBucket bucket : buckets) {
            timePeriods.findByPeriodId(bucket.getPeriod()).ifPresent(period -> periods.put(period.getPeriodId(), period));
        }
        Instant closesAt = CycleContextService.endOfDay(task.getCutoffDate());
        boolean writable = run.getStatus() == RunStatus.OPEN
                && task.getStatus() == TaskStatus.OPEN
                && !Instant.now().isAfter(closesAt);
        return new AsmCycleContext(cluster, vertical, run, task, buckets, periods, closesAt,
                writable, dealers, submittedDealers);
    }

        @Transactional(readOnly = true)
        public java.util.Optional<AsmCycleContext> resolveForCycleScan(Jwt jwt, String cycleId) {
                try {
                        return java.util.Optional.of(resolve(jwt, cycleId));
                } catch (ApiException exception) {
                        if ("ERR_TASK_NOT_FOUND".equals(exception.getErrorCode())) {
                                return java.util.Optional.empty();
                        }
                        throw exception;
                }
        }

    public void requireWritable(AsmCycleContext context) {
                requireOpenRunAndBeforeCutoff(context);
                if (context.task().getStatus() == TaskStatus.SUBMITTED) {
                        throw ApiException.conflict("ERR_TASK_SUBMITTED", "The CSM task is already submitted.");
        }
        if (context.task().getStatus() != TaskStatus.OPEN) {
            throw ApiException.conflict("ERR_TASK_LOCKED", "The CSM task is locked (" + context.task().getStatus() + ").");
        }
        }

        public void requireOpenRunAndBeforeCutoff(AsmCycleContext context) {
                if (context.run().getStatus() != RunStatus.OPEN) {
                        throw ApiException.conflict("ERR_CYCLE_NOT_OPEN", "Cycle " + context.cycleId() + " is not open.");
                }
        if (Instant.now().isAfter(context.closesAt())) {
            throw ApiException.conflict("ERR_WINDOW_CLOSED", "The CSM editing window has closed.");
        }
    }
}
