package com.recallbox.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Standard error body (rest-api-contracts.md section 1) plus the optional existingResourceId used on duplicate-URL conflicts. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        List<FieldErrorDto> fieldErrors,
        String traceId,
        UUID existingResourceId) {

    public record FieldErrorDto(String field, String message) { }
}
