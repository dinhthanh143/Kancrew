package com.kancrew.security;

import com.kancrew.config.AuthRateLimitProperties;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public class AuthRateLimiter {

    private static final long WINDOW_SECONDS = 60L;
    private static final int MAX_BUCKETS_BEFORE_PRUNE = 10_000;

    private final AuthRateLimitProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, WindowCounter> buckets = new ConcurrentHashMap<>();

    public AuthRateLimiter(AuthRateLimitProperties properties) {
        this(properties, Clock.systemUTC());
    }

    public AuthRateLimiter(AuthRateLimitProperties properties, Clock clock) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public RateLimitDecision tryConsume(String path, String clientIp) {
        if (!properties.isEnabled()) {
            return RateLimitDecision.allow();
        }

        EndpointBucket bucketSpec = resolveBucket(path);
        String normalizedIp = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        String key = bucketSpec.group() + "|" + normalizedIp;

        Instant now = clock.instant();
        if (buckets.size() > MAX_BUCKETS_BEFORE_PRUNE) {
            pruneExpired(now);
        }

        WindowCounter counter = buckets.computeIfAbsent(key, ignored -> new WindowCounter(now));
        return counter.tryAcquire(now, bucketSpec.limit());
    }

    private EndpointBucket resolveBucket(String path) {
        if (path == null) {
            return new EndpointBucket("DEFAULT_AUTH", positiveOrDefault(properties.getDefaultAuthMaxPerMinute(), 30));
        }
        if (path.endsWith("/login")) {
            return new EndpointBucket("LOGIN", positiveOrDefault(properties.getLoginMaxPerMinute(), 10));
        }
        if (path.endsWith("/register")) {
            return new EndpointBucket("REGISTER", positiveOrDefault(properties.getRegisterMaxPerMinute(), 5));
        }
        if (path.endsWith("/forgot-password")) {
            return new EndpointBucket("FORGOT_PASSWORD", positiveOrDefault(properties.getForgotPasswordMaxPerMinute(), 5));
        }
        return new EndpointBucket("DEFAULT_AUTH", positiveOrDefault(properties.getDefaultAuthMaxPerMinute(), 30));
    }

    private int positiveOrDefault(int configured, int fallback) {
        return configured > 0 ? configured : fallback;
    }

    private void pruneExpired(Instant now) {
        buckets.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
    }

    private record EndpointBucket(String group, int limit) {
    }

    public record RateLimitDecision(boolean allowed, long retryAfterSeconds) {
        public static RateLimitDecision allow() {
            return new RateLimitDecision(true, 0L);
        }

        public static RateLimitDecision deny(long retryAfterSeconds) {
            return new RateLimitDecision(false, Math.max(1L, retryAfterSeconds));
        }
    }

    private static final class WindowCounter {
        private Instant windowStart;
        private int count;

        private WindowCounter(Instant windowStart) {
            this.windowStart = windowStart;
            this.count = 0;
        }

        private synchronized RateLimitDecision tryAcquire(Instant now, int limit) {
            Instant windowEnd = windowStart.plusSeconds(WINDOW_SECONDS);
            if (!now.isBefore(windowEnd)) {
                windowStart = now;
                count = 1;
                return RateLimitDecision.allow();
            }

            if (count < limit) {
                count++;
                return RateLimitDecision.allow();
            }

            long remaining = Math.max(1L, windowEnd.getEpochSecond() - now.getEpochSecond());
            return RateLimitDecision.deny(remaining);
        }

        private synchronized boolean isExpired(Instant now) {
            return !now.isBefore(windowStart.plusSeconds(WINDOW_SECONDS));
        }
    }
}
