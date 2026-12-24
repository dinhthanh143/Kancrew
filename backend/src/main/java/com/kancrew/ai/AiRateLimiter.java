package com.kancrew.ai;

import com.kancrew.config.AiProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AiRateLimiter {

    private static final long WINDOW_SECONDS = 60L;
    private static final int MAX_BUCKETS_BEFORE_PRUNE = 10_000;

    private final AiProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, WindowCounter> buckets = new ConcurrentHashMap<>();

    @Autowired
    public AiRateLimiter(AiProperties properties) {
        this(properties, Clock.systemUTC());
    }

    AiRateLimiter(AiProperties properties, Clock clock) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public RateLimitResult tryConsume(UUID userId, AiFeature feature) {
        int limit = properties.getPerUserRequestsPerMinute() > 0
                ? properties.getPerUserRequestsPerMinute()
                : 10;

        String userPart = userId != null ? userId.toString() : "system";
        String featurePart = feature != null ? feature.name() : "DEFAULT";
        String key = userPart + "|" + featurePart;

        Instant now = clock.instant();
        if (buckets.size() > MAX_BUCKETS_BEFORE_PRUNE) {
            buckets.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
        }

        WindowCounter counter = buckets.computeIfAbsent(key, ignored -> new WindowCounter(now));
        return counter.tryAcquire(now, limit);
    }

    public record RateLimitResult(boolean allowed, long retryAfterSeconds) {
        public static RateLimitResult allow() {
            return new RateLimitResult(true, 0L);
        }

        public static RateLimitResult deny(long retryAfterSeconds) {
            return new RateLimitResult(false, Math.max(1L, retryAfterSeconds));
        }
    }

    private static final class WindowCounter {
        private Instant windowStart;
        private int count;

        private WindowCounter(Instant windowStart) {
            this.windowStart = windowStart;
            this.count = 0;
        }

        private synchronized RateLimitResult tryAcquire(Instant now, int limit) {
            Instant windowEnd = windowStart.plusSeconds(WINDOW_SECONDS);
            if (!now.isBefore(windowEnd)) {
                windowStart = now;
                count = 1;
                return RateLimitResult.allow();
            }
            if (count < limit) {
                count++;
                return RateLimitResult.allow();
            }
            long retryAfter = Math.max(1L, windowEnd.getEpochSecond() - now.getEpochSecond());
            return RateLimitResult.deny(retryAfter);
        }

        private synchronized boolean isExpired(Instant now) {
            return !now.isBefore(windowStart.plusSeconds(WINDOW_SECONDS));
        }
    }
}
