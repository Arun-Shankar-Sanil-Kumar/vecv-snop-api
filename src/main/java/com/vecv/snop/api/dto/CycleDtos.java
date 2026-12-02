package com.vecv.snop.api.dto;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;

public final class CycleDtos {

    private CycleDtos() {
    }

    public record DealerReference(String code, String name) {
    }

    public record MonthTotal(String periodId, String label, BigDecimal value) {
    }

    public record CycleTotals(List<MonthTotal> months, Integer blankLines) {
    }

    public record Permissions(boolean canEdit, boolean canAddFert, boolean canSubmit) {
    }

    public record DealerCycleSummary(
            String cycleId,
            String cycleLabel,
            DealerReference dealer,
            String status,
            Instant closesAt,
            Integer lines,
            CycleTotals totals,
            Permissions permissions,
            String taskId,
            Integer version) {
    }
}
