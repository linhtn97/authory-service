package com.linhtn.authory_service.modules.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.linhtn.cache_core.model.CacheKey;
import com.linhtn.cache_core.model.CachePolicy;
import com.linhtn.cache_core.service.CacheService;
import com.linhtn.ratelimit_core.service.InMemoryRateLimiter;
import com.linhtn.security_mfa.model.MfaChallenge;
import com.linhtn.security_mfa.model.MfaFactor;

class MfaPlatformInfrastructureTest {

    @Test
    @DisplayName("RedisMfaChallengeStore should store, read, and evict challenges via CacheService")
    void shouldUsePlatformCacheServiceForChallenges() {
        CacheService cacheService = mock(CacheService.class);
        RedisMfaChallengeStore store = new RedisMfaChallengeStore(cacheService);

        MfaChallenge created =
                store.createChallenge(
                        "user-1", "PAYMENT_TRANSFER", MfaFactor.TOTP, Duration.ofMinutes(5));

        CacheKey expectedKey = CacheKey.of("mfa:challenge", created.ticketId());
        verify(cacheService).put(eq(expectedKey), eq(created), any(CachePolicy.class));

        when(cacheService.get(expectedKey, MfaChallenge.class)).thenReturn(Optional.of(created));
        assertThat(store.findChallenge(created.ticketId())).contains(created);

        store.consumeChallenge(created.ticketId());
        verify(cacheService).evict(expectedKey);
    }

    @Test
    @DisplayName("RedisMfaReplayStore should enforce single-use replay protection via RateLimiter")
    void shouldUsePlatformRateLimiterForReplayProtection() {
        RedisMfaReplayStore store = new RedisMfaReplayStore(new InMemoryRateLimiter());

        assertThat(store.markIfUnused("totp:user-1:12345", Duration.ofSeconds(90))).isTrue();
        assertThat(store.markIfUnused("totp:user-1:12345", Duration.ofSeconds(90))).isFalse();
        assertThat(store.markIfUnused("totp:user-1:12346", Duration.ofSeconds(90))).isTrue();
    }

    @Test
    @DisplayName("MfaVerificationAttemptLimiter should trigger on the 5th failure via RateLimiter")
    void shouldTriggerOnMaxAttemptsViaPlatformRateLimiter() {
        MfaVerificationAttemptLimiter limiter =
                new MfaVerificationAttemptLimiter(new InMemoryRateLimiter());

        for (int i = 1; i <= 4; i++) {
            assertThat(limiter.isFailureLimitExceeded("jti-1", 5, Duration.ofMinutes(5))).isFalse();
        }
        assertThat(limiter.isFailureLimitExceeded("jti-1", 5, Duration.ofMinutes(5))).isTrue();

        limiter.reset("jti-1");
        assertThat(limiter.isFailureLimitExceeded("jti-1", 5, Duration.ofMinutes(5))).isFalse();
    }
}
