package com.vecv.snop.api.dto;

import com.vecv.snop.api.dto.CycleDtos.CycleTotals;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;

public final class SubmissionDtos {

    private SubmissionDtos() {
    }

    public record SubmissionWarning(String code, String message, Integer lineCount) {
    }

    public record SubmitPreview(
            String status,
            Integer lines,
            CycleTotals totals,
            List<SubmissionWarning> warnings,
            String recipient,
            Instant reopenUntil,
            String taskId,
            Integer version) {
    }

    public record SubmitRequest(
            @NotBlank String taskId,
            @NotNull @Min(0) Integer expectedVersion) {
    }

    public record SubmitResult(
            String taskId,
            String status,
            Instant submittedAt,
            String recipient,
            Instant reopenUntil) {
    }
}
