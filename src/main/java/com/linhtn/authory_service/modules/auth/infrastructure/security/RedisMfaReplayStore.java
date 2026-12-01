package com.linhtn.authory_service.modules.auth.infrastructure.security;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.linhtn.ratelimit_core.service.InMemoryRateLimiter;
import com.linhtn.ratelimit_core.service.RateLimiter;
import com.linhtn.security_mfa.port.MfaReplayStore;

/**
 * Distributed {@link MfaReplayStore} powered by platform {@link RateLimiter} ({@code
 * platform-ratelimit-core} / {@code platform-ratelimit-redis}).
 *
 * <p>Uses a sliding-window quota of {@code limit = 1} over the replay TTL, which executes
 * atomically via Redis Lua script in {@code RedisSlidingWindowRateLimiter} (or {@link
 * InMemoryRateLimiter} in local/unit test environments).
 */
@Component
public class RedisMfaReplayStore implements MfaReplayStore {

    private static final String KEY_PREFIX = "mfa:replay:";

    private final RateLimiter rateLimiter;

    @Autowired
    public RedisMfaReplayStore(@Autowired(required = false) RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter != null ? rateLimiter : new InMemoryRateLimiter();
    }

    @Override
    public boolean markIfUnused(String key, Duration ttl) {
        if (key == null || key.isBlank()) {
            return false;
        }
        Duration effectiveTtl =
                (ttl != null && !ttl.isNegative() && !ttl.isZero()) ? ttl : Duration.ofMinutes(5);
        return rateLimiter.tryAcquire(KEY_PREFIX + key, 1L, effectiveTtl).allowed();
    }
}
