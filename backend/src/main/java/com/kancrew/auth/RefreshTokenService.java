package com.kancrew.auth;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.JwtProperties;
import com.kancrew.security.JwtService;
import com.kancrew.security.TokenHashUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final SecurityAuditService securityAuditService;
    private final JwtProperties jwtProperties;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            JwtService jwtService,
            SecurityAuditService securityAuditService,
            JwtProperties jwtProperties
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.securityAuditService = securityAuditService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public IssuedTokens issueSessionTokens(User user, String userAgent, String ipAddress) {
        UUID familyId = UUID.randomUUID();
        return createTokenInFamily(user, familyId, userAgent, ipAddress);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public IssuedTokens rotateRefreshToken(String rawRefreshToken, String userAgent, String ipAddress) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("MISSING_REFRESH_TOKEN", "Refresh token is missing");
        }

        String tokenHash = TokenHashUtil.sha256Hex(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("INVALID_REFRESH_TOKEN", "Invalid refresh token"));

        Instant now = Instant.now();
        User user = existing.getUser();

        if (existing.isRevoked()) {
            log.warn("Refresh token reuse detected familyId={} userId={}", existing.getFamilyId(), user.getId());
            refreshTokenRepository.revokeAllByFamilyId(existing.getFamilyId(), now, "TOKEN_REUSE_DETECTED");
            securityAuditService.record(
                    user.getId(),
                    "TOKEN_REUSE_DETECTED",
                    "REFRESH_TOKEN_FAMILY",
                    existing.getFamilyId().toString(),
                    Map.of(
                            "familyId", existing.getFamilyId().toString(),
                            "replayedTokenId", existing.getId().toString()
                    ),
                    ipAddress
            );
            throw new UnauthorizedException("TOKEN_REUSE_DETECTED", "Refresh token reuse detected. Please log in again.");
        }

        if (existing.isExpired(now)) {
            existing.setRevokedAt(now);
            existing.setRevokedReason("EXPIRED");
            refreshTokenRepository.save(existing);
            throw new UnauthorizedException("REFRESH_TOKEN_EXPIRED", "Refresh token has expired");
        }

        if (user.getStatus() == UserStatus.SUSPENDED) {
            refreshTokenRepository.revokeAllByUserId(user.getId(), now, "USER_SUSPENDED");
            throw new UnauthorizedException("ACCOUNT_SUSPENDED", "Account is suspended");
        }

        IssuedTokens nextTokens = createTokenInFamily(user, existing.getFamilyId(), userAgent, ipAddress);
        existing.setRevokedAt(now);
        existing.setRevokedReason("ROTATED");
        existing.setReplacedByTokenId(nextTokens.refreshTokenId());
        existing.setLastUsedAt(now);
        refreshTokenRepository.save(existing);

        return nextTokens;
    }

    @Transactional
    public void revokeByRawToken(String rawRefreshToken, String reason) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String tokenHash = TokenHashUtil.sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevokedAt(Instant.now());
                token.setRevokedReason(reason);
                refreshTokenRepository.save(token);
            }
        });
    }

    @Transactional
    public void revokeAllForUser(UUID userId, String reason) {
        refreshTokenRepository.revokeAllByUserId(userId, Instant.now(), reason);
    }

    @Transactional
    public void revokeSessionById(UUID userId, UUID sessionId) {
        RefreshToken token = refreshTokenRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        if (!token.isRevoked()) {
            token.setRevokedAt(Instant.now());
            token.setRevokedReason("SESSION_REVOKED_BY_USER");
            refreshTokenRepository.save(token);
        }
    }

    @Transactional(readOnly = true)
    public List<RefreshToken> listActiveSessions(UUID userId) {
        return refreshTokenRepository
                .findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByLastUsedAtDesc(userId, Instant.now());
    }

    private IssuedTokens createTokenInFamily(User user, UUID familyId, String userAgent, String ipAddress) {
        Instant now = Instant.now();
        String rawRefreshToken = TokenHashUtil.generateOpaqueToken();

        RefreshToken entity = new RefreshToken();
        entity.setUser(user);
        entity.setFamilyId(familyId);
        entity.setTokenHash(TokenHashUtil.sha256Hex(rawRefreshToken));
        entity.setUserAgent(truncate(userAgent, 500));
        entity.setIpAddress(truncate(ipAddress, 45));
        entity.setLastUsedAt(now);
        entity.setExpiresAt(now.plusMillis(jwtProperties.getRefreshExpirationMs()));

        RefreshToken saved = refreshTokenRepository.save(entity);
        String accessToken = jwtService.issueAccessToken(user);
        return new IssuedTokens(accessToken, rawRefreshToken, familyId, saved.getId(), user.getId());
    }

    private String truncate(String val, int maxLen) {
        if (val == null) return null;
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }
}
