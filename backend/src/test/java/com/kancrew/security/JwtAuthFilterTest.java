package com.kancrew.security;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.config.JwtProperties;
import com.kancrew.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = JwtAuthFilterTest.ProtectedStubController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class,
        JwtAuthFilterTest.ProtectedStubController.class
})
class JwtAuthFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @RestController
    static class ProtectedStubController {
        @GetMapping("/api/v1/protected-ping")
        ApiResponse<String> ping(@AuthenticationPrincipal AuthenticatedUser principal) {
            return ApiResponse.ok(principal.username());
        }
    }

    @Test
    void rejectsUnauthenticatedOrInvalidBearerWith401ApiResponse() throws Exception {
        mockMvc.perform(get("/api/v1/protected-ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/protected-ping")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void authenticatesValidBearerJwtIntoSecurityContext() throws Exception {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("minhanh");
        user.setSystemRole(SystemRole.STANDARD_USER);
        String jwt = jwtService.issueAccessToken(user);

        mockMvc.perform(get("/api/v1/protected-ping")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("minhanh"));
    }
}
