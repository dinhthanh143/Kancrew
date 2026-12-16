package com.kancrew.auth.validation;

import com.kancrew.auth.UserRepository;
import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class AuthValidationService {

    private final UserRepository userRepository;

    public AuthValidationService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public void validateUniqueForRegistration(String rawUsername, String rawEmail) {
        String username = AuthValidationRules.normalizeUsername(rawUsername);
        String email = AuthValidationRules.normalizeEmail(rawEmail);

        List<FieldErrorDetail> conflicts = new ArrayList<>();
        if (userRepository.existsByUsername(username)) {
            conflicts.add(new FieldErrorDetail("username", "Username is already taken", "UNIQUE_USERNAME"));
        }
        if (userRepository.existsByEmail(email)) {
            conflicts.add(new FieldErrorDetail("email", "Email is already registered", "UNIQUE_EMAIL"));
        }
        if (!conflicts.isEmpty()) {
            throw new ConflictException(
                    "ACCOUNT_ALREADY_EXISTS",
                    "Username or email is already in use",
                    conflicts
            );
        }
    }

    @Transactional(readOnly = true)
    public void assertValidAndAvailableUsername(String rawUsername) {
        String normalized = AuthValidationRules.normalizeUsername(rawUsername);
        if (!AuthValidationRules.isValidUsernameFormat(normalized)) {
            throw new BadRequestException(
                    "INVALID_USERNAME",
                    "Username must be 3-30 lowercase chars (a-z, 0-9, ., _, -)"
            );
        }
        if (AuthValidationRules.isReservedUsername(normalized)) {
            throw new BadRequestException(
                    "RESERVED_USERNAME",
                    "Username cannot contain reserved system keywords"
            );
        }
        if (userRepository.existsByUsername(normalized)) {
            throw new ConflictException(
                    "USERNAME_TAKEN",
                    "Username is already taken",
                    List.of(new FieldErrorDetail("username", "Username is already taken", "UNIQUE_USERNAME"))
            );
        }
    }

    @Transactional(readOnly = true)
    public UsernameAvailabilityResponse checkUsernameAvailability(String rawUsername) {
        String normalized = AuthValidationRules.normalizeUsername(rawUsername);
        if (!AuthValidationRules.isValidUsernameFormat(normalized)) {
            return new UsernameAvailabilityResponse(normalized, false, "INVALID_FORMAT");
        }
        if (AuthValidationRules.isReservedUsername(normalized)) {
            return new UsernameAvailabilityResponse(normalized, false, "RESERVED_USERNAME");
        }
        boolean taken = userRepository.existsByUsername(normalized);
        return new UsernameAvailabilityResponse(normalized, !taken, taken ? "ALREADY_TAKEN" : null);
    }
}
