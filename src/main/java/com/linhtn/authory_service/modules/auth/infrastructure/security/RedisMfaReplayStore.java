package com.linhtn.authory_service.modules.auth.infrastructure.security;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.linhtn.security_mfa.port.MfaReplayStore;
import com.linhtn.security_mfa.service.InMemoryMfaReplayStore;

/**
 * Distributed Redis-backed {@link MfaReplayStore} using atomic {@code SET NX EX} with a bounded
 * local memory fallback when Redis is unavailable.
 */
@Component
public class RedisMfaReplayStore implements MfaReplayStore {

    private static final Logger log = LoggerFactory.getLogger(RedisMfaReplayStore.class);
    private static final String KEY_PREFIX = "authory:mfa:replay:";

    private final StringRedisTemplate redisTemplate;
    private final InMemoryMfaReplayStore localFallback = new InMemoryMfaReplayStore();

    public RedisMfaReplayStore(@Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean markIfUnused(String key, Duration ttl) {
        if (key == null || key.isBlank()) {
            return false;
        }
        Duration effectiveTtl =
                (ttl != null && !ttl.isNegative() && !ttl.isZero()) ? ttl : Duration.ofMinutes(5);

        if (redisTemplate != null) {
            try {
                Boolean claimed =
                        redisTemplate
                                .opsForValue()
                                .setIfAbsent(KEY_PREFIX + key, "1", effectiveTtl);
                return Boolean.TRUE.equals(claimed);
            } catch (Exception e) {
                log.warn(
                        "Failed to record MFA replay key in Redis, falling back to local memory: {}",
                        e.getMessage());
            }
        }

        return localFallback.markIfUnused(key, effectiveTtl);
    }
}
