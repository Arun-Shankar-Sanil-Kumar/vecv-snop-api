package com.vecv.snop.api.error;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException exception, HttpServletRequest request) {
        return respond(exception.getStatus(), exception.getErrorCode(), exception.getCategory(),
                exception.isRetryable(), exception.getMessage(), exception.getFieldErrors(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception, HttpServletRequest request) {
        List<ApiError.FieldError> fields = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiError.FieldError(error.getField(),
                        error.getDefaultMessage() == null ? "invalid" : "invalid", error.getDefaultMessage()))
                .toList();
        return respond(HttpStatus.UNPROCESSABLE_ENTITY, "ERR_VALIDATION", "CLIENT_FAULT", false,
                "Request body failed validation.", fields, request);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingRequestHeaderException.class, HttpRequestMethodNotSupportedException.class})
    public ResponseEntity<ApiError> handleBadInput(Exception exception, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, "ERR_BAD_REQUEST", "CLIENT_FAULT", false,
                "The request could not be understood.", null, request);
    }

    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    public ResponseEntity<ApiError> handleConcurrency(Exception exception, HttpServletRequest request) {
        return respond(HttpStatus.CONFLICT, "ERR_OPTIMISTIC_LOCK", "CONFLICT", false,
                "The resource changed while the request was in flight. Reload and retry.", null, request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(NoResourceFoundException exception, HttpServletRequest request) {
        return respond(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "CLIENT_FAULT", false,
                "No resource matches the requested URI.", null, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception exception, HttpServletRequest request) {
        log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), exception);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "ERR_INTERNAL", "SERVER_FAULT", true,
                "An unexpected error occurred. Quote the requestId when reporting this.", null, request);
    }

    private ResponseEntity<ApiError> respond(HttpStatusCode status, String errorCode, String category,
                                              boolean retryable, String message,
                                              List<ApiError.FieldError> fieldErrors, HttpServletRequest request) {
        String requestId = UUID.randomUUID().toString();
        ApiError body = new ApiError(errorCode, category, retryable, message, requestId, fieldErrors);
        return ResponseEntity.status(status)
                .header("X-Request-Id", requestId)
                .header("X-Error-Code", errorCode)
                .body(body);
    }
}
