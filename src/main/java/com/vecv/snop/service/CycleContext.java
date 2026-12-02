package com.vecv.snop.service;

import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.TimeBucket;
import com.vecv.snop.domain.TimePeriod;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.WorkflowTask;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record CycleContext(
        String dealerId,
        DimensionMember dealer,
        WorkflowRun run,
        WorkflowTask task,
        List<TimeBucket> buckets,
        Map<String, TimePeriod> periods,
        Instant closesAt,
        boolean writable) {

    public String cycleId() {
        return run.getWorkflowRunId();
    }

    public String scenarioId() {
        return run.getScenario();
    }
}
