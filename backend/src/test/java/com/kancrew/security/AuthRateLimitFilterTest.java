package com.kancrew.security;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.AuthController;
import com.kancrew.auth.AuthService;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
@TestPropertySource(properties = {
        "kancrew.security.rate-limit.login-max-per-minute=2"
})
class AuthRateLimitFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private SecurityAuditService securityAuditService;

    @Test
    void returns429WithRetryAfterAndLogsSecurityAuditWhenThresholdExceeded() throws Exception {
        when(authService.login(any(), any(), any()))
                .thenThrow(new UnauthorizedException("INVALID_CREDENTIALS", "Invalid credentials"));

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"identifier": "@dinhthanh", "password": "WrongPassword1!"}
                                    """))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier": "@dinhthanh", "password": "WrongPassword1!"}
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));

        verify(securityAuditService, atLeastOnce()).record(
                eq(null),
                eq("AUTH_RATE_LIMITED"),
                eq("AUTH_ENDPOINT"),
                eq("/api/v1/auth/login"),
                any(),
                any()
        );
    }
}
