package com.kancrew.auth;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.JwtProperties;
import com.kancrew.security.JwtService;
import com.kancrew.security.TokenHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private SecurityAuditService securityAuditService;

    private JwtService jwtService;
    private RefreshTokenService refreshTokenService;
    private User activeUser;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret("test-only-kancrew-jwt-secret-key-at-least-256-bits-long");
        props.setAccessExpirationMs(900_000L);
        props.setRefreshExpirationMs(604_800_000L);
        jwtService = new JwtService(props);
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, jwtService, securityAuditService, props);

        activeUser = new User();
        activeUser.setId(UUID.randomUUID());
        activeUser.setUsername("dinhthanh");
        activeUser.setEmail("thanh.dd@kancrew.vn");
        activeUser.setSystemRole(SystemRole.STANDARD_USER);
        activeUser.setStatus(UserStatus.ACTIVE);
    }

    @Test
    void issueSessionTokensStoresOnlySha256HashInDb() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken rt = inv.getArgument(0);
            if (rt.getId() == null) rt.setId(UUID.randomUUID());
            return rt;
        });

        IssuedTokens issued = refreshTokenService.issueSessionTokens(activeUser, "Chrome/131", "127.0.0.1");

        assertThat(issued.accessToken()).isNotBlank();
        assertThat(issued.rawRefreshToken()).isNotBlank();

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshToken saved = captor.getValue();

        String expectedHash = TokenHashUtil.sha256Hex(issued.rawRefreshToken());
        assertThat(saved.getTokenHash()).isEqualTo(expectedHash);
        assertThat(saved.getTokenHash()).isNotEqualTo(issued.rawRefreshToken());
        assertThat(saved.getFamilyId()).isNotNull();
        assertThat(saved.getUserAgent()).isEqualTo("Chrome/131");
        assertThat(saved.getIpAddress()).isEqualTo("127.0.0.1");
    }

    @Test
    void rotateRefreshTokenRevokesOldTokenAndPreservesFamilyId() {
        String oldRaw = "raw-old-token-value";
        UUID familyId = UUID.randomUUID();
        RefreshToken oldEntity = new RefreshToken();
        oldEntity.setId(UUID.randomUUID());
        oldEntity.setUser(activeUser);
        oldEntity.setFamilyId(familyId);
        oldEntity.setTokenHash(TokenHashUtil.sha256Hex(oldRaw));
        oldEntity.setExpiresAt(Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHashForUpdate(oldEntity.getTokenHash()))
                .thenReturn(Optional.of(oldEntity));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken rt = inv.getArgument(0);
            if (rt.getId() == null) rt.setId(UUID.randomUUID());
            return rt;
        });

        IssuedTokens rotated = refreshTokenService.rotateRefreshToken(oldRaw, "Chrome/131", "10.0.0.2");

        assertThat(rotated.rawRefreshToken()).isNotEqualTo(oldRaw);
        assertThat(rotated.familyId()).isEqualTo(familyId);
        assertThat(oldEntity.getRevokedAt()).isNotNull();
        assertThat(oldEntity.getRevokedReason()).isEqualTo("ROTATED");
        assertThat(oldEntity.getReplacedByTokenId()).isEqualTo(rotated.refreshTokenId());
    }

    @Test
    void replayingRevokedTokenRevokesEntireFamilyAndLogsSecurityAudit() {
        String replayedRaw = "replayed-revoked-token";
        UUID familyId = UUID.randomUUID();
        RefreshToken revokedEntity = new RefreshToken();
        revokedEntity.setId(UUID.randomUUID());
        revokedEntity.setUser(activeUser);
        revokedEntity.setFamilyId(familyId);
        revokedEntity.setTokenHash(TokenHashUtil.sha256Hex(replayedRaw));
        revokedEntity.setExpiresAt(Instant.now().plusSeconds(3600));
        revokedEntity.setRevokedAt(Instant.now().minusSeconds(60));
        revokedEntity.setRevokedReason("ROTATED");

        when(refreshTokenRepository.findByTokenHashForUpdate(revokedEntity.getTokenHash()))
                .thenReturn(Optional.of(revokedEntity));

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken(replayedRaw, "Attacker/1.0", "203.0.113.5"))
                .isInstanceOf(UnauthorizedException.class)
                .satisfies(ex -> assertThat(((UnauthorizedException) ex).getCode()).isEqualTo("TOKEN_REUSE_DETECTED"));

        verify(refreshTokenRepository).revokeAllByFamilyId(eq(familyId), any(Instant.class), eq("TOKEN_REUSE_DETECTED"));
        verify(securityAuditService).record(
                eq(activeUser.getId()),
                eq("TOKEN_REUSE_DETECTED"),
                eq("REFRESH_TOKEN_FAMILY"),
                eq(familyId.toString()),
                argThat(meta -> familyId.toString().equals(meta.get("familyId"))),
                eq("203.0.113.5")
        );
    }

    @Test
    void suspendedUserCannotRotateRefreshToken() {
        activeUser.setStatus(UserStatus.SUSPENDED);
        String raw = "active-token-for-suspended-user";
        RefreshToken token = new RefreshToken();
        token.setId(UUID.randomUUID());
        token.setUser(activeUser);
        token.setFamilyId(UUID.randomUUID());
        token.setTokenHash(TokenHashUtil.sha256Hex(raw));
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHashForUpdate(token.getTokenHash()))
                .thenReturn(Optional.of(token));

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken(raw, "Chrome", "127.0.0.1"))
                .isInstanceOf(UnauthorizedException.class)
                .satisfies(ex -> assertThat(((UnauthorizedException) ex).getCode()).isEqualTo("ACCOUNT_SUSPENDED"));

        verify(refreshTokenRepository).revokeAllByUserId(eq(activeUser.getId()), any(Instant.class), eq("USER_SUSPENDED"));
    }
}
