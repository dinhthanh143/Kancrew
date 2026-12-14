package com.kancrew.common;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record FieldErrorDetail(
        String field,
        String message,
        String code
) {
    public FieldErrorDetail(String field, String message) {
        this(field, message, null);
    }
}
