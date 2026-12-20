package com.kancrew.auth.oauth;

import com.kancrew.auth.AuthSessionResult;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserStatus;
import com.kancrew.auth.dto.AuthTokenResponse;
import com.kancrew.auth.dto.UserResponse;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.config.SecurityConfig;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import com.kancrew.security.RefreshCookieHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GoogleAuthController.class)
@Import({
        GlobalExceptionHandler.class,
        TraceIdFilter.class,
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        RefreshCookieHelper.class
})
class GoogleAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private GoogleAuthService googleAuthService;

    @Test
    void googleLoginSetsHttpOnlyRefreshCookieAndReturnsOnboardingFlag() throws Exception {
        UserResponse userDto = new UserResponse(
                UUID.randomUUID(), "g_tmp123", "new@kancrew.vn", "New User",
                null, SystemRole.STANDARD_USER, UserStatus.ACTIVE, true, false
        );
        when(googleAuthService.authenticateWithGoogle(any(), any(), any()))
                .thenReturn(new AuthSessionResult(new AuthTokenResponse("jwt-google", 900L, userDto), "refresh-google"));

        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idToken": "google-id-token"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("kancrew_refresh_token=refresh-google")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.user.onboardingCompleted").value(false));
    }

    @Test
    void onboardingRequiresAuthAndRejectsReservedUsername() throws Exception {
        mockMvc.perform(post("/api/v1/auth/google/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "dinhthanh"}
                                """))
                .andExpect(status().isUnauthorized());

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("g_tmp123");
        user.setSystemRole(SystemRole.STANDARD_USER);
        String jwt = jwtService.issueAccessToken(user);

        mockMvc.perform(post("/api/v1/auth/google/onboarding")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "admin_reserved"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        UserResponse updated = new UserResponse(
                user.getId(), "thanh.dev", "new@kancrew.vn", "New User",
                null, SystemRole.STANDARD_USER, UserStatus.ACTIVE, true, true
        );
        when(googleAuthService.completeOnboarding(eq(user.getId()), any()))
                .thenReturn(new AuthTokenResponse("jwt-updated", 900L, updated));

        mockMvc.perform(post("/api/v1/auth/google/onboarding")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "thanh.dev"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("jwt-updated"))
                .andExpect(jsonPath("$.data.user.username").value("thanh.dev"))
                .andExpect(jsonPath("$.data.user.onboardingCompleted").value(true));
    }
}
