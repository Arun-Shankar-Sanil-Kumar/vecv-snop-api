package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.CycleResponse;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.TimePeriod;
import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.enums.RunStatus;
import com.vecv.snop.repository.WorkflowRunRepository;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AsmCycleService {

    private static final List<String> PERIODS = List.of("W1", "W2", "W3", "W4", "AUG", "SEP");
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final WorkflowRunRepository runs;
    private final CsmCycleContextService contexts;
    private final int tolerancePct;

    public AsmCycleService(WorkflowRunRepository runs, CsmCycleContextService contexts,
                           @org.springframework.beans.factory.annotation.Value("${app.asm.tolerance-pct:10}") int tolerancePct) {
        this.runs = runs;
        this.contexts = contexts;
        this.tolerancePct = tolerancePct;
    }

    @Transactional(readOnly = true)
    public CycleResponse current(Jwt jwt) {
        for (WorkflowRun run : runs.findByStatusOrderByStartedAtDesc(RunStatus.OPEN)) {
            java.util.Optional<AsmCycleContext> candidate = contexts.resolveForCycleScan(jwt, run.getWorkflowRunId());
            if (candidate.isEmpty()) {
                continue;
            }
            AsmCycleContext context = candidate.orElseThrow();
            TimePeriod planningPeriod = context.buckets().stream()
                    .map(bucket -> context.periods().get(bucket.getPeriod()))
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .orElseThrow(() -> ApiException.conflict("ERR_CYCLE_PERIODS_MISSING",
                            "The current CSM cycle has no configured time periods."));
            int year = planningPeriod.getCalendarYear() != null ? planningPeriod.getCalendarYear()
                    : planningPeriod.getStartDate().getYear();
            int month = planningPeriod.getCalendarMonth() != null ? planningPeriod.getCalendarMonth()
                    : planningPeriod.getStartDate().getMonthValue();
            String label = run.getCycleType() == null ? run.getWorkflowRunId() : run.getCycleType();
            return new CycleResponse(run.getWorkflowRunId(), label,
                    YearMonth.of(year, month).format(MONTH_FORMAT), PERIODS,
                    context.closesAt(), run.getStatus().name(), tolerancePct);
        }
        throw ApiException.notFound("ERR_CYCLE_NOT_FOUND", "No open cycle is available for the assigned CSM cluster.");
    }
}