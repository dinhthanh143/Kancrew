package com.kancrew.auth;

import com.kancrew.auth.dto.ActiveSessionResponse;
import com.kancrew.auth.dto.AuthTokenResponse;
import com.kancrew.auth.dto.UserResponse;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.SecurityConfig;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import com.kancrew.security.RefreshCookieHelper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
@Import({
        GlobalExceptionHandler.class,
        TraceIdFilter.class,
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        RefreshCookieHelper.class
})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;

    private User sampleUser() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("dinhthanh");
        user.setEmail("thanh.dd@kancrew.vn");
        user.setFullName("Đinh Đình Thành");
        user.setSystemRole(SystemRole.STANDARD_USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setOnboardingCompleted(true);
        return user;
    }

    @Test
    void loginSetsHttpOnlyRefreshCookieAndDoesNotExposeRefreshTokenInBody() throws Exception {
        User user = sampleUser();
        UserResponse userDto = UserResponse.from(user);
        AuthSessionResult sessionResult = new AuthSessionResult(
                new AuthTokenResponse("access-jwt-1", 900L, userDto),
                "secret-refresh-token"
        );
        when(authService.login(any(), any(), any())).thenReturn(sessionResult);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier": "@dinhthanh", "password": "Password123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("kancrew_refresh_token=secret-refresh-token")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("access-jwt-1"))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist());
    }

    @Test
    void refreshClearsCookieWhenReuseDetected() throws Exception {
        when(authService.refreshByCookie(eq("stale-token"), any(), any()))
                .thenThrow(new UnauthorizedException("TOKEN_REUSE_DETECTED", "Refresh token reuse detected"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("kancrew_refresh_token", "stale-token")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.error.code").value("TOKEN_REUSE_DETECTED"));
    }

    @Test
    void meAndSessionsRequireAuthenticationAndReturnCurrentUserData() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());

        User user = sampleUser();
        String jwt = jwtService.issueAccessToken(user);
        when(authService.getCurrentUser(user.getId())).thenReturn(UserResponse.from(user));
        when(authService.listActiveSessions(eq(user.getId()), any()))
                .thenReturn(List.of(new ActiveSessionResponse(
                        UUID.randomUUID(), "Chrome/131", "127.0.0.1", Instant.now(), Instant.now(), Instant.now().plusSeconds(3600), true
                )));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("dinhthanh"));

        mockMvc.perform(get("/api/v1/auth/sessions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].current").value(true));

        UUID sessionId = UUID.randomUUID();
        mockMvc.perform(delete("/api/v1/auth/sessions/" + sessionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk());
        verify(authService).revokeSession(user.getId(), sessionId);
    }

    @Test
    void logoutAllAndForgotPasswordBehaveAsExpected() throws Exception {
        User user = sampleUser();
        String jwt = jwtService.issueAccessToken(user);

        mockMvc.perform(post("/api/v1/auth/logout-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
        verify(authService).logoutAll(user.getId());

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "nobody@kancrew.vn"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
