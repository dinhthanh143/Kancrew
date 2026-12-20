package com.kancrew.auth.oauth;

import com.kancrew.auth.AuthSessionResult;
import com.kancrew.auth.dto.AuthTokenResponse;
import com.kancrew.common.ApiResponse;
import com.kancrew.security.AuthenticatedUser;
import com.kancrew.security.RefreshCookieHelper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class GoogleAuthController {

    private final GoogleAuthService googleAuthService;
    private final RefreshCookieHelper refreshCookieHelper;

    public GoogleAuthController(
            GoogleAuthService googleAuthService,
            RefreshCookieHelper refreshCookieHelper
    ) {
        this.googleAuthService = googleAuthService;
        this.refreshCookieHelper = refreshCookieHelper;
    }

    @PostMapping("/google")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> authenticateWithGoogle(
            @RequestBody GoogleLoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthSessionResult result = googleAuthService.authenticateWithGoogle(
                request,
                httpRequest.getHeader(HttpHeaders.USER_AGENT),
                httpRequest.getRemoteAddr()
        );
        httpResponse.addHeader(
                HttpHeaders.SET_COOKIE,
                refreshCookieHelper.buildRefreshCookie(result.rawRefreshToken()).toString()
        );
        return ResponseEntity.ok(ApiResponse.ok(result.response()));
    }

    @PostMapping("/google/onboarding")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> completeOnboarding(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody GoogleOnboardingRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                googleAuthService.completeOnboarding(principal.userId(), request)
        ));
    }
}
