package com.vecv.snop.api.error;

import java.util.List;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;
    private final String category;
    private final boolean retryable;
    private final List<ApiError.FieldError> fieldErrors;

    protected ApiException(HttpStatus status, String errorCode, String category, boolean retryable,
                           String message, List<ApiError.FieldError> fieldErrors) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.category = category;
        this.retryable = retryable;
        this.fieldErrors = fieldErrors;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getCategory() {
        return category;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public List<ApiError.FieldError> getFieldErrors() {
        return fieldErrors;
    }

    public static ApiException notFound(String errorCode, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, errorCode, "CLIENT_FAULT", false, message, null);
    }

    public static ApiException forbidden(String errorCode, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, errorCode, "AUTHORIZATION", false, message, null);
    }

    public static ApiException unauthorized(String errorCode, String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, errorCode, "AUTHENTICATION", false, message, null);
    }

    public static ApiException conflict(String errorCode, String message) {
        return new ApiException(HttpStatus.CONFLICT, errorCode, "CONFLICT", false, message, null);
    }

    public static ApiException preconditionFailed(String errorCode, String message) {
        return new ApiException(HttpStatus.PRECONDITION_FAILED, errorCode, "CONFLICT", false, message, null);
    }

    public static ApiException preconditionRequired(String errorCode, String message) {
        return new ApiException(HttpStatus.PRECONDITION_REQUIRED, errorCode, "CLIENT_FAULT", false, message, null);
    }

    public static ApiException unprocessable(String errorCode, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, errorCode, "DOMAIN_FAULT", false, message, null);
    }

    public static ApiException unprocessable(String errorCode, String message, List<ApiError.FieldError> fieldErrors) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, errorCode, "CLIENT_FAULT", false, message, fieldErrors);
    }

    public static ApiException badRequest(String errorCode, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, errorCode, "CLIENT_FAULT", false, message, null);
    }

    public static ApiException serverFault(String errorCode, String message) {
        return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, errorCode, "SERVER_FAULT", true, message, null);
    }
}
