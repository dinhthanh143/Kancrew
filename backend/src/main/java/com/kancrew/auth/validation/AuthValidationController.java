package com.kancrew.auth.validation;

import com.kancrew.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthValidationController {

    private final AuthValidationService authValidationService;

    public AuthValidationController(AuthValidationService authValidationService) {
        this.authValidationService = authValidationService;
    }

    @GetMapping("/check-username")
    public ResponseEntity<ApiResponse<UsernameAvailabilityResponse>> checkUsername(
            @RequestParam("username") String username
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authValidationService.checkUsernameAvailability(username)));
    }

    @PostMapping("/validate-registration")
    public ResponseEntity<ApiResponse<UsernameAvailabilityResponse>> validateRegistration(
            @Valid @RequestBody RegisterValidationRequest request
    ) {
        String normalizedUsername = AuthValidationRules.normalizeUsername(request.username());
        authValidationService.validateUniqueForRegistration(normalizedUsername, request.email());
        return ResponseEntity.ok(ApiResponse.ok(new UsernameAvailabilityResponse(normalizedUsername, true, null)));
    }
}
