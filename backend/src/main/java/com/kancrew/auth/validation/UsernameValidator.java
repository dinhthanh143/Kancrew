package com.kancrew.auth.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class UsernameValidator implements ConstraintValidator<ValidUsername, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String trimmed = value.trim();
        if (!AuthValidationRules.isValidUsernameFormat(trimmed)) {
            return false;
        }
        if (AuthValidationRules.isReservedUsername(trimmed)) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "Username cannot contain reserved system keywords (admin, root, system, support)"
            ).addConstraintViolation();
            return false;
        }
        return true;
    }
}
