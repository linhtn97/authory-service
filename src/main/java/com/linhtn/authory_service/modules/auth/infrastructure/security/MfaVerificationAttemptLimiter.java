package com.linhtn.authory_service.modules.auth.infrastructure.security;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.linhtn.ratelimit_core.service.InMemoryRateLimiter;
import com.linhtn.ratelimit_core.service.RateLimiter;

/**
 * Tracks failed MFA login verification attempts per {@code mfaToken} JTI using platform {@link
 * RateLimiter} ({@code platform-ratelimit-core} / {@code platform-ratelimit-redis}) to prevent
 * distributed brute-force attacks across cluster pods.
 */
@Component
public class MfaVerificationAttemptLimiter {

    private static final String KEY_PREFIX = "mfa:attempts:";

    private final RateLimiter rateLimiter;

    @Autowired
    public MfaVerificationAttemptLimiter(@Autowired(required = false) RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter != null ? rateLimiter : new InMemoryRateLimiter();
    }

    /**
     * Records a failed MFA verification attempt and returns {@code true} once the caller has
     * reached or exceeded {@code maxAttempts} within {@code ttl}.
     */
    public boolean isFailureLimitExceeded(String key, int maxAttempts, Duration ttl) {
        if (key == null || key.isBlank() || maxAttempts <= 1) {
            return true;
        }
        Duration effectiveTtl =
                (ttl != null && !ttl.isNegative() && !ttl.isZero()) ? ttl : Duration.ofMinutes(5);
        // Allow (maxAttempts - 1) prior failures; on the maxAttempts-th failure, tryAcquire rejects
        return !rateLimiter.tryAcquire(KEY_PREFIX + key, maxAttempts - 1L, effectiveTtl).allowed();
    }

    public void reset(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        rateLimiter.reset(KEY_PREFIX + key);
    }
}
