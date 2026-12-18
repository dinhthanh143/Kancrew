package com.kancrew.security;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = "test-only-kancrew-jwt-secret-key-at-least-256-bits-long";
    private JwtProperties props;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        props = new JwtProperties();
        props.setSecret(TEST_SECRET);
        props.setAccessExpirationMs(900_000L);
        props.setRefreshExpirationMs(604_800_000L);
        jwtService = new JwtService(props);
    }

    @Test
    void issuesAndParsesAccessTokenWithRequiredClaims() {
        User user = new User();
        UUID userId = UUID.randomUUID();
        user.setId(userId);
        user.setUsername("dinhthanh");
        user.setSystemRole(SystemRole.STANDARD_USER);

        String token = jwtService.issueAccessToken(user);
        AuthenticatedUser principal = jwtService.parseAndValidateAccessToken(token);

        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.username()).isEqualTo("dinhthanh");
        assertThat(principal.systemRole()).isEqualTo(SystemRole.STANDARD_USER);
        assertThat(principal.jti()).isNotBlank();

        Claims raw = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        long ttlMs = raw.getExpiration().getTime() - raw.getIssuedAt().getTime();
        assertThat(ttlMs).isEqualTo(900_000L);
    }

    @Test
    void rejectsTamperedOrExpiredAccessToken() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("minhanh");
        user.setSystemRole(SystemRole.STANDARD_USER);

        String valid = jwtService.issueAccessToken(user);
        String tampered = valid.substring(0, valid.length() - 4) + "xxxx";
        assertThatThrownBy(() -> jwtService.parseAndValidateAccessToken(tampered))
                .isInstanceOf(RuntimeException.class);

        JwtProperties expiredProps = new JwtProperties();
        expiredProps.setSecret(TEST_SECRET);
        expiredProps.setAccessExpirationMs(-1_000L);
        JwtService expiredJwtService = new JwtService(expiredProps);
        String expired = expiredJwtService.issueAccessToken(user);

        assertThatThrownBy(() -> jwtService.parseAndValidateAccessToken(expired))
                .isInstanceOf(RuntimeException.class);
    }
}
