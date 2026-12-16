package com.kancrew.auth.validation;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record UsernameAvailabilityResponse(
        String username,
        boolean available,
        String reason
) {
}
