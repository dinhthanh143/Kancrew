package com.kancrew.security;

import com.kancrew.config.AuthRateLimitProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AuthRateLimiterTest {

    @Test
    void enforcesPerEndpointLimitsAndResetsAfterWindow() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-21T03:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };

        AuthRateLimitProperties props = new AuthRateLimitProperties();
        props.setLoginMaxPerMinute(3);
        props.setRegisterMaxPerMinute(2);

        AuthRateLimiter limiter = new AuthRateLimiter(props, mutableClock);

        assertThat(limiter.tryConsume("/api/v1/auth/login", "10.0.0.1").allowed()).isTrue();
        assertThat(limiter.tryConsume("/api/v1/auth/login", "10.0.0.1").allowed()).isTrue();
        assertThat(limiter.tryConsume("/api/v1/auth/login", "10.0.0.1").allowed()).isTrue();

        AuthRateLimiter.RateLimitDecision blocked = limiter.tryConsume("/api/v1/auth/login", "10.0.0.1");
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isGreaterThan(0);

        // Separate IP and separate endpoint keep independent buckets
        assertThat(limiter.tryConsume("/api/v1/auth/login", "10.0.0.2").allowed()).isTrue();
        assertThat(limiter.tryConsume("/api/v1/auth/register", "10.0.0.1").allowed()).isTrue();

        // Advance past 60s window
        now.set(now.get().plusSeconds(61));
        assertThat(limiter.tryConsume("/api/v1/auth/login", "10.0.0.1").allowed()).isTrue();
    }
}
