package com.vecv.snop.service;

import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.TimePeriod;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.WorkflowTask;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record AsmCycleContext(
        DimensionMember cluster,
        DimensionMember vertical,
        WorkflowRun run,
        WorkflowTask task,
        List<TimeBucket> buckets,
        Map<String, TimePeriod> periods,
        Instant closesAt,
        boolean writable,
        List<DimensionMember> dealers,
        List<String> submittedDealerIds) {

    public String cycleId() {
        return run.getWorkflowRunId();
    }

    public String clusterId() {
        return cluster.getMemberId();
    }

    public String verticalId() {
        return vertical.getMemberId();
    }
}
