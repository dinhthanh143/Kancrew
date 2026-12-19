package com.kancrew.auth;

import com.kancrew.auth.dto.ActiveSessionResponse;
import com.kancrew.auth.dto.AuthTokenResponse;
import com.kancrew.auth.dto.ForgotPasswordRequest;
import com.kancrew.auth.dto.LoginRequest;
import com.kancrew.auth.dto.RegisterRequest;
import com.kancrew.auth.dto.ResetPasswordRequest;
import com.kancrew.auth.dto.UserResponse;
import com.kancrew.auth.dto.VerifyEmailRequest;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.JwtProperties;
import com.kancrew.security.AuthenticatedUser;
import com.kancrew.security.RefreshCookieHelper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshCookieHelper refreshCookieHelper;
    private final JwtProperties jwtProperties;

    public AuthController(
            AuthService authService,
            RefreshCookieHelper refreshCookieHelper,
            JwtProperties jwtProperties
    ) {
        this.authService = authService;
        this.refreshCookieHelper = refreshCookieHelper;
        this.jwtProperties = jwtProperties;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthSessionResult result = authService.register(
                request,
                httpRequest.getHeader(HttpHeaders.USER_AGENT),
                httpRequest.getRemoteAddr()
        );
        attachRefreshCookie(httpResponse, result.rawRefreshToken());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(result.response(), "Registration successful"));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthSessionResult result = authService.login(
                request,
                httpRequest.getHeader(HttpHeaders.USER_AGENT),
                httpRequest.getRemoteAddr()
        );
        attachRefreshCookie(httpResponse, result.rawRefreshToken());
        return ResponseEntity.ok(ApiResponse.ok(result.response()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> refresh(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String rawRefreshToken = extractRefreshCookie(httpRequest);
        try {
            AuthSessionResult result = authService.refreshByCookie(
                    rawRefreshToken,
                    httpRequest.getHeader(HttpHeaders.USER_AGENT),
                    httpRequest.getRemoteAddr()
            );
            attachRefreshCookie(httpResponse, result.rawRefreshToken());
            return ResponseEntity.ok(ApiResponse.ok(result.response()));
        } catch (UnauthorizedException ex) {
            clearRefreshCookie(httpResponse);
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String rawRefreshToken = extractRefreshCookie(httpRequest);
        authService.logout(rawRefreshToken);
        clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(ApiResponse.okMessage("Logged out"));
    }

    @PostMapping("/logout-all")
    public ResponseEntity<ApiResponse<Void>> logoutAll(
            @AuthenticationPrincipal AuthenticatedUser principal,
            HttpServletResponse httpResponse
    ) {
        authService.logoutAll(principal.userId());
        clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(ApiResponse.okMessage("Logged out from all devices"));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> me(
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getCurrentUser(principal.userId())));
    }

    @GetMapping("/sessions")
    public ResponseEntity<ApiResponse<List<ActiveSessionResponse>>> sessions(
            @AuthenticationPrincipal AuthenticatedUser principal,
            HttpServletRequest httpRequest
    ) {
        String rawRefreshToken = extractRefreshCookie(httpRequest);
        return ResponseEntity.ok(ApiResponse.ok(
                authService.listActiveSessions(principal.userId(), rawRefreshToken)
        ));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> revokeSession(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID sessionId
    ) {
        authService.revokeSession(principal.userId(), sessionId);
        return ResponseEntity.ok(ApiResponse.okMessage("Session revoked"));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        authService.requestPasswordReset(request.email(), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.okMessage(
                "If that email exists in our system, password reset instructions have been sent."
        ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request
    ) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.okMessage("Password has been reset successfully"));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<Void>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request
    ) {
        authService.verifyEmail(request);
        return ResponseEntity.ok(ApiResponse.okMessage("Email verified successfully"));
    }

    private void attachRefreshCookie(HttpServletResponse response, String rawToken) {
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookieHelper.buildRefreshCookie(rawToken).toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookieHelper.clearRefreshCookie().toString());
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String cookieName = jwtProperties.getRefreshCookieName();
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
