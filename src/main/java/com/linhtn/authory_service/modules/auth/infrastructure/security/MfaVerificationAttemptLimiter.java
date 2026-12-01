package com.linhtn.authory_service.modules.auth.infrastructure.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Tracks failed MFA login verification attempts per {@code mfaToken} JTI across cluster pods (with
 * local fallback) to prevent distributed brute-force attacks.
 */
@Component
public class MfaVerificationAttemptLimiter {

    private static final Logger log = LoggerFactory.getLogger(MfaVerificationAttemptLimiter.class);
    private static final String KEY_PREFIX = "authory:mfa:attempts:";
    private static final int MAX_LOCAL_ENTRIES = 10_000;

    private final StringRedisTemplate redisTemplate;
    private final Map<String, LocalCounter> localCounters = new ConcurrentHashMap<>();

    public MfaVerificationAttemptLimiter(
            @Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public int recordFailure(String key, Duration ttl) {
        if (key == null || key.isBlank()) {
            return 1;
        }
        Duration effectiveTtl =
                (ttl != null && !ttl.isNegative() && !ttl.isZero()) ? ttl : Duration.ofMinutes(5);

        if (redisTemplate != null) {
            try {
                String redisKey = KEY_PREFIX + key;
                Long count = redisTemplate.opsForValue().increment(redisKey);
                if (count != null && count == 1L) {
                    redisTemplate.expire(redisKey, effectiveTtl);
                }
                return count != null ? count.intValue() : 1;
            } catch (Exception e) {
                log.warn(
                        "Failed to increment MFA attempt counter in Redis, falling back to local memory: {}",
                        e.getMessage());
            }
        }

        Instant now = Instant.now();
        if (localCounters.size() >= MAX_LOCAL_ENTRIES) {
            localCounters.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
        }
        LocalCounter counter =
                localCounters.compute(
                        key,
                        (k, existing) -> {
                            if (existing == null || now.isAfter(existing.expiresAt())) {
                                return new LocalCounter(
                                        new AtomicInteger(1), now.plus(effectiveTtl));
                            }
                            existing.count().incrementAndGet();
                            return existing;
                        });
        return counter.count().get();
    }

    public void reset(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(KEY_PREFIX + key);
            } catch (Exception e) {
                log.warn("Failed to reset MFA attempt counter in Redis: {}", e.getMessage());
            }
        }
        localCounters.remove(key);
    }

    private record LocalCounter(AtomicInteger count, Instant expiresAt) {}
}
