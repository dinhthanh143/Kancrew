package com.kancrew.auth.validation;

import com.kancrew.auth.UserRepository;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthValidationRulesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuthValidationService authValidationService;

    record SampleDto(
            @ValidUsername String username,
            @ValidPassword String password
    ) {}

    @ParameterizedTest
    @ValueSource(strings = {"dinhthanh", "minh.anh", "dev_01-team", "abc"})
    void validUsernamesPassValidation(String username) {
        Set<ConstraintViolation<SampleDto>> violations = validator.validate(new SampleDto(username, "Password123"));
        assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ab",
            "UpperCase",
            "has space",
            "bad@char",
            "admin",
            "root",
            "system",
            "support",
            "my_admin_user",
            "support.team",
            "kancrew"
    })
    void invalidOrReservedUsernamesFailValidation(String username) {
        Set<ConstraintViolation<SampleDto>> violations = validator.validate(new SampleDto(username, "Password123"));
        assertThat(violations).isNotEmpty();
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("username"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Password1", "Kancrew#2026", "Abcdefg8"})
    void strongPasswordsPassValidation(String password) {
        Set<ConstraintViolation<SampleDto>> violations = validator.validate(new SampleDto("dinhthanh", password));
        assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"short1A", "alllowercase1", "ALLUPPERCASE1", "NoDigitsHere"})
    void weakPasswordsFailValidation(String password) {
        Set<ConstraintViolation<SampleDto>> violations = validator.validate(new SampleDto("dinhthanh", password));
        assertThat(violations).isNotEmpty();
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("password"));
    }

    @Test
    void normalizesUsernameAndEmail() {
        assertThat(AuthValidationRules.normalizeUsername("  @DinhThanh  ")).isEqualTo("dinhthanh");
        assertThat(AuthValidationRules.normalizeEmail("  Thanh.DD@Kancrew.VN ")).isEqualTo("thanh.dd@kancrew.vn");
    }

    @Test
    void validateUniqueForRegistrationThrowsConflictWithFieldErrorsWhenBothTaken() {
        when(userRepository.existsByUsername("dinhthanh")).thenReturn(true);
        when(userRepository.existsByEmail("thanh@kancrew.vn")).thenReturn(true);

        assertThatThrownBy(() -> authValidationService.validateUniqueForRegistration(" @DinhThanh ", " THANH@kancrew.vn "))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> {
                    ConflictException ce = (ConflictException) ex;
                    assertThat(ce.getCode()).isEqualTo("ACCOUNT_ALREADY_EXISTS");
                    assertThat(ce.getFieldErrors()).extracting("field")
                            .containsExactlyInAnyOrder("username", "email");
                });
    }

    @Test
    void validateUniqueForRegistrationPassesWhenBothAvailable() {
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("new@kancrew.vn")).thenReturn(false);

        authValidationService.validateUniqueForRegistration("newuser", "new@kancrew.vn");
    }

    @Test
    void checkUsernameAvailabilityRejectsReservedWithoutQueryingDb() {
        UsernameAvailabilityResponse res = authValidationService.checkUsernameAvailability("admin_dev");
        assertThat(res.available()).isFalse();
        assertThat(res.reason()).isEqualTo("RESERVED_USERNAME");
    }

    @Test
    void assertValidAndAvailableUsernameRejectsInvalidFormat() {
        assertThatThrownBy(() -> authValidationService.assertValidAndAvailableUsername("bad!"))
                .isInstanceOf(BadRequestException.class);
    }
}
