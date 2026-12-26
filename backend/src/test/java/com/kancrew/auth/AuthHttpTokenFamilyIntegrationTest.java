package com.kancrew.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.dto.LoginRequest;
import com.kancrew.auth.dto.RegisterRequest;
import com.kancrew.auth.validation.AuthValidationService;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.config.SecurityConfig;
import com.kancrew.project.ProjectInvitationRepository;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import com.kancrew.security.ProjectAccessGuard;
import com.kancrew.security.RefreshCookieHelper;
import com.kancrew.security.TokenHashUtil;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        RefreshCookieHelper.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class,
        AuthService.class,
        RefreshTokenService.class,
        AuthValidationService.class,
        ProjectAccessGuard.class
})
class AuthHttpTokenFamilyIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private RefreshTokenRepository refreshTokenRepository;
    @MockitoBean private PasswordResetTokenRepository passwordResetTokenRepository;
    @MockitoBean private EmailVerificationTokenRepository emailVerificationTokenRepository;
    @MockitoBean private ProjectInvitationRepository projectInvitationRepository;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    private final Map<UUID, User> usersById = new ConcurrentHashMap<>();
    private final Map<String, RefreshToken> tokensByHash = new ConcurrentHashMap<>();

    @BeforeEach
    void setUpStores() {
        usersById.clear();
        tokensByHash.clear();

        when(userRepository.existsByUsername(anyString())).thenAnswer(inv ->
                usersById.values().stream().anyMatch(u -> u.getUsername().equalsIgnoreCase(inv.getArgument(0)))
        );
        when(userRepository.existsByEmail(anyString())).thenAnswer(inv ->
                usersById.values().stream().anyMatch(u -> u.getEmail().equalsIgnoreCase(inv.getArgument(0)))
        );
        when(userRepository.findByUsername(anyString())).thenAnswer(inv ->
                usersById.values().stream().filter(u -> u.getUsername().equalsIgnoreCase(inv.getArgument(0))).findFirst()
        );
        when(userRepository.findByEmail(anyString())).thenAnswer(inv ->
                usersById.values().stream().filter(u -> u.getEmail().equalsIgnoreCase(inv.getArgument(0))).findFirst()
        );
        when(userRepository.findById(any(UUID.class))).thenAnswer(inv ->
                Optional.ofNullable(usersById.get(inv.getArgument(0)))
        );
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(UUID.randomUUID());
            usersById.put(u.getId(), u);
            return u;
        });

        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken rt = inv.getArgument(0);
            if (rt.getId() == null) rt.setId(UUID.randomUUID());
            tokensByHash.put(rt.getTokenHash(), rt);
            return rt;
        });
        when(refreshTokenRepository.findByTokenHashForUpdate(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(tokensByHash.get(inv.getArgument(0))));
        when(refreshTokenRepository.revokeAllByFamilyId(any(UUID.class), any(Instant.class), anyString()))
                .thenAnswer(inv -> {
                    UUID familyId = inv.getArgument(0);
                    Instant now = inv.getArgument(1);
                    String reason = inv.getArgument(2);
                    int count = 0;
                    for (RefreshToken rt : tokensByHash.values()) {
                        if (familyId.equals(rt.getFamilyId()) && rt.getRevokedAt() == null) {
                            rt.setRevokedAt(now);
                            rt.setRevokedReason(reason);
                            count++;
                        }
                    }
                    return count;
                });
    }

    @Test
    void fullHttpRegisterLoginRotateAndReplayTokenFamilyRevocationFlow() throws Exception {
        // 1. Register -> BCrypt password, SHA-256 refresh hash in store, HttpOnly cookie
        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(
                                "alice_dev",
                                "Alice Nguyen",
                                "Alice@Kancrew.VN",
                                "StrongPass123",
                                null
                        ))))
                .andExpect(status().isCreated())
                .andExpect(cookie().exists("kancrew_refresh_token"))
                .andExpect(cookie().httpOnly("kancrew_refresh_token", true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andReturn();

        Cookie cookie0 = regResult.getResponse().getCookie("kancrew_refresh_token");
        assertThat(cookie0).isNotNull();
        String raw0 = cookie0.getValue();
        assertThat(tokensByHash).doesNotContainKey(raw0);
        assertThat(tokensByHash).containsKey(TokenHashUtil.sha256Hex(raw0));

        User persistedUser = usersById.values().iterator().next();
        assertThat(passwordEncoder.matches("StrongPass123", persistedUser.getPasswordHash())).isTrue();

        // 2. Login via @username issues fresh token family + cookie1
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("@alice_dev", "StrongPass123"))))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("kancrew_refresh_token"))
                .andReturn();

        Cookie cookie1 = loginResult.getResponse().getCookie("kancrew_refresh_token");
        assertThat(cookie1).isNotNull();
        String raw1 = cookie1.getValue();

        // 3. Rotate cookie1 -> cookie2 (same familyId, cookie1 revoked)
        MvcResult rotateResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(cookie1))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("kancrew_refresh_token"))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();

        Cookie cookie2 = rotateResult.getResponse().getCookie("kancrew_refresh_token");
        assertThat(cookie2).isNotNull();
        assertThat(cookie2.getValue()).isNotEqualTo(raw1);
        RefreshToken token1 = tokensByHash.get(TokenHashUtil.sha256Hex(raw1));
        RefreshToken token2 = tokensByHash.get(TokenHashUtil.sha256Hex(cookie2.getValue()));
        assertThat(token1.isRevoked()).isTrue();
        assertThat(token1.getReplacedByTokenId()).isEqualTo(token2.getId());
        assertThat(token2.getFamilyId()).isEqualTo(token1.getFamilyId());

        // 4. Attacker replays stolen cookie1 -> 401 TOKEN_REUSE_DETECTED, revokes ENTIRE family, clears cookie!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(cookie1))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_REUSE_DETECTED"))
                .andExpect(cookie().maxAge("kancrew_refresh_token", 0));

        assertThat(token2.isRevoked()).isTrue();
        assertThat(token2.getRevokedReason()).isEqualTo("TOKEN_REUSE_DETECTED");
        verify(securityAuditService, atLeastOnce()).record(
                eq(persistedUser.getId()),
                eq("TOKEN_REUSE_DETECTED"),
                eq("REFRESH_TOKEN_FAMILY"),
                eq(token1.getFamilyId().toString()),
                any(),
                any()
        );

        // 5. Legitimate cookie2 from compromised family is ALSO rejected now -> 401
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(cookie2))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_REUSE_DETECTED"));
    }
}
