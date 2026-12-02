package com.vecv.snop.api.dto;

import com.vecv.snop.api.error.ApiError;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class IndentDtos {

    private IndentDtos() {
    }

    public record ProductReference(
            String memberId,
            String fertCode,
            String description,
            String model,
            String mpg,
            String eicherSegment,
            String subVertical,
            String tonnage,
            String fuel,
            String application,
            String acType) {
    }

    public record DealerStockBreakdown(
            BigDecimal under60Days,
            BigDecimal days60To90,
            BigDecimal days90To180,
            BigDecimal over180Days,
            BigDecimal total) {
    }

        public record LivePosBreakdown(BigDecimal monthOpeningStock, BigDecimal livePos) {
    }

        public record PipelineBreakdown(BigDecimal confirmed, BigDecimal fa, BigDecimal fc, BigDecimal hotInquiry) {
    }

        public record TrendBreakdown(BigDecimal l3, BigDecimal l6, BigDecimal l12, BigDecimal lysm) {
    }

    public record IndentPeriodCell(
            String periodId,
            String label,
            BigDecimal value,
            BigDecimal wasValue,
            boolean editable,
            Integer version) {
    }

    public record IndentLine(
            String lineId,
            ProductReference product,
            BigDecimal stock,
            DealerStockBreakdown stockBreakdown,
            BigDecimal livePos,
            LivePosBreakdown livePosBreakdown,
            PipelineBreakdown pipeline,
            BigDecimal offTakeL3,
            TrendBreakdown offTakeTrend,
            BigDecimal retailL3,
            TrendBreakdown retailTrend,
            BigDecimal lastCycle,
            List<IndentPeriodCell> periods,
            Integer version) {
    }

    public record IndentLinePage(
            Integer page,
            Integer size,
            Long totalElements,
            Integer totalPages,
            List<IndentLine> items) {
    }

    public record IndentCell(
            String factId,
            String measure,
            String periodId,
            String productMemberId,
            String orgMemberId,
            BigDecimal value,
            Integer version,
            Instant updatedAt) {
    }

    public record RejectedCell(String lineId, String periodId, ApiError error) {
    }

    public record IndentBatchResult(List<IndentCell> saved, List<RejectedCell> rejected) {
    }

    public record FertOption(
            String productMemberId,
            ProductReference product,
            boolean canAdd) {
    }

    public record FertOptions(
            String cycleId,
            boolean canAddFert,
            Long totalElements,
            List<FertOption> items) {
    }

    public record AddIndentLineRequest(@NotBlank String productMemberId) {
    }

    public record CellSaveRequest(
            @NotNull @Min(0) @Digits(integer = 14, fraction = 4) BigDecimal value,
            @NotNull @Min(0) Integer expectedVersion) {
    }

    public record CellBatchSaveRequest(@NotEmpty List<@Valid BatchCell> cells) {
    }

    public record BatchCell(
            @NotBlank String lineId,
            @NotBlank String periodId,
            @NotNull @Min(0) @Digits(integer = 14, fraction = 4) BigDecimal value,
            @NotNull @Min(0) Integer expectedVersion) {
    }
}
