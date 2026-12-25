package com.recallbox.exception;

import com.recallbox.dto.ErrorResponse.FieldErrorDto;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** Business/validation failure that maps directly to the documented error body. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<FieldErrorDto> fieldErrors;
    private final UUID existingResourceId;
    private final Long retryAfterSeconds;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of(), null, null);
    }

    public ApiException(HttpStatus status, String code, String message, List<FieldErrorDto> fieldErrors,
                        UUID existingResourceId, Long retryAfterSeconds) {
        super(message);
        this.status = status;
        this.code = code;
        this.fieldErrors = fieldErrors == null ? List.of() : fieldErrors;
        this.existingResourceId = existingResourceId;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public static ApiException notFound(String what) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", what + " not found");
    }

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    public static ApiException invalidField(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "The request contains invalid fields.",
                List.of(new FieldErrorDto(field, message)), null, null);
    }

    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    public static ApiException duplicateResource(UUID existingId) {
        return new ApiException(HttpStatus.CONFLICT, "RESOURCE_ALREADY_EXISTS", "You have already saved this URL.",
                List.of(), existingId, null);
    }

    public static ApiException unauthenticated(String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static ApiException rateLimited(long retryAfterSeconds) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests. Please slow down.",
                List.of(), null, retryAfterSeconds);
    }

    public static ApiException upstream(String message) {
        return new ApiException(HttpStatus.BAD_GATEWAY, "UPSTREAM_PROVIDER_ERROR", message);
    }

    public static ApiException unavailable(String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", message);
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
    public List<FieldErrorDto> getFieldErrors() { return fieldErrors; }
    public UUID getExistingResourceId() { return existingResourceId; }
    public Long getRetryAfterSeconds() { return retryAfterSeconds; }
}
