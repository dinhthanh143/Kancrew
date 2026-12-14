package com.kancrew.common;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        String code,
        String message,
        List<FieldErrorDetail> fieldErrors,
        String traceId,
        Instant timestamp
) {
    public ApiError {
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
        timestamp = timestamp == null ? Instant.now() : timestamp;
    }

    public static ApiError of(String code, String message, String traceId) {
        return new ApiError(code, message, List.of(), traceId, Instant.now());
    }

    public static ApiError of(String code, String message, List<FieldErrorDetail> fieldErrors, String traceId) {
        return new ApiError(code, message, fieldErrors, traceId, Instant.now());
    }
}
