package com.vecv.snop.api.error;

import java.util.List;

public record ApiError(
        String errorCode,
        String category,
        boolean retryable,
        String message,
        String requestId,
        List<FieldError> fieldErrors) {

    public record FieldError(String field, String code, String message) {
    }

    public static ApiError of(String errorCode, String category, boolean retryable, String message, String requestId) {
        return new ApiError(errorCode, category, retryable, message, requestId, null);
    }
}
