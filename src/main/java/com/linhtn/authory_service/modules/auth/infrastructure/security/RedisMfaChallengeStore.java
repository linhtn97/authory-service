package com.linhtn.authory_service.modules.auth.infrastructure.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.linhtn.cache_core.model.CacheKey;
import com.linhtn.cache_core.model.CachePolicy;
import com.linhtn.cache_core.service.CacheService;
import com.linhtn.security_mfa.model.MfaChallenge;
import com.linhtn.security_mfa.model.MfaFactor;
import com.linhtn.security_mfa.port.MfaChallengeStore;
import com.linhtn.security_mfa.service.InMemoryMfaChallengeStore;

/**
 * Distributed {@link MfaChallengeStore} backed by platform {@link CacheService} ({@code
 * platform-cache-core} / {@code platform-cache-redis}), with a bounded in-memory fallback when no
 * {@link CacheService} bean is present.
 */
@Component
public class RedisMfaChallengeStore implements MfaChallengeStore {

    private static final String CACHE_NAMESPACE = "mfa:challenge";

    private final CacheService cacheService;
    private final InMemoryMfaChallengeStore localFallback = new InMemoryMfaChallengeStore();

    @Autowired
    public RedisMfaChallengeStore(@Autowired(required = false) CacheService cacheService) {
        this.cacheService = cacheService;
    }

    @Override
    public MfaChallenge createChallenge(
            String userId, String action, MfaFactor factor, Duration ttl) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(action, "action must not be null");

        Duration effectiveTtl =
                (ttl != null && !ttl.isNegative() && !ttl.isZero()) ? ttl : Duration.ofMinutes(5);
        MfaFactor effectiveFactor = factor != null ? factor : MfaFactor.ANY;

        if (cacheService != null) {
            String ticketId = UUID.randomUUID().toString();
            Instant expiresAt = Instant.now().plus(effectiveTtl);
            MfaChallenge challenge =
                    new MfaChallenge(ticketId, userId, action, effectiveFactor, expiresAt);

            CachePolicy policy =
                    CachePolicy.builder()
                            .ttl(effectiveTtl)
                            .jitterRatio(0.0)
                            .cacheNullValues(false)
                            .build();
            cacheService.put(CacheKey.of(CACHE_NAMESPACE, ticketId), challenge, policy);
            return challenge;
        }

        return localFallback.createChallenge(userId, action, effectiveFactor, effectiveTtl);
    }

    @Override
    public Optional<MfaChallenge> findChallenge(String ticketId) {
        if (ticketId == null || ticketId.isBlank()) {
            return Optional.empty();
        }

        if (cacheService != null) {
            CacheKey cacheKey = CacheKey.of(CACHE_NAMESPACE, ticketId);
            Optional<MfaChallenge> challengeOpt = cacheService.get(cacheKey, MfaChallenge.class);
            if (challengeOpt.isPresent() && challengeOpt.get().isExpired()) {
                cacheService.evict(cacheKey);
                return Optional.empty();
            }
            return challengeOpt;
        }

        return localFallback.findChallenge(ticketId);
    }

    @Override
    public void consumeChallenge(String ticketId) {
        if (ticketId == null || ticketId.isBlank()) {
            return;
        }
        if (cacheService != null) {
            cacheService.evict(CacheKey.of(CACHE_NAMESPACE, ticketId));
        }
        localFallback.consumeChallenge(ticketId);
    }
}
