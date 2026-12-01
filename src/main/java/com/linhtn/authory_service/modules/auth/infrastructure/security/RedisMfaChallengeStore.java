package com.linhtn.authory_service.modules.auth.infrastructure.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.linhtn.security_mfa.model.MfaChallenge;
import com.linhtn.security_mfa.model.MfaFactor;
import com.linhtn.security_mfa.port.MfaChallengeStore;
import com.linhtn.security_mfa.service.InMemoryMfaChallengeStore;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Distributed Redis-backed {@link MfaChallengeStore} so step-up challenge tickets can be created on
 * one pod and validated/consumed on another, with a bounded in-memory fallback.
 */
@Component
public class RedisMfaChallengeStore implements MfaChallengeStore {

    private static final Logger log = LoggerFactory.getLogger(RedisMfaChallengeStore.class);
    private static final String KEY_PREFIX = "authory:mfa:challenge:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final InMemoryMfaChallengeStore localFallback = new InMemoryMfaChallengeStore();

    public RedisMfaChallengeStore(
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            @Autowired(required = false) ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper != null ? objectMapper : JsonMapper.builder().build();
    }

    @Override
    public MfaChallenge createChallenge(
            String userId, String action, MfaFactor factor, Duration ttl) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(action, "action must not be null");

        Duration effectiveTtl =
                (ttl != null && !ttl.isNegative() && !ttl.isZero()) ? ttl : Duration.ofMinutes(5);
        MfaFactor effectiveFactor = factor != null ? factor : MfaFactor.ANY;

        if (redisTemplate != null) {
            try {
                String ticketId = UUID.randomUUID().toString();
                Instant expiresAt = Instant.now().plus(effectiveTtl);
                MfaChallenge challenge =
                        new MfaChallenge(ticketId, userId, action, effectiveFactor, expiresAt);

                ObjectNode node = objectMapper.createObjectNode();
                node.put("ticketId", ticketId);
                node.put("userId", userId);
                node.put("action", action);
                node.put("factor", effectiveFactor.name());
                node.put("expiresAt", expiresAt.toEpochMilli());

                redisTemplate
                        .opsForValue()
                        .set(
                                KEY_PREFIX + ticketId,
                                objectMapper.writeValueAsString(node),
                                effectiveTtl);
                return challenge;
            } catch (Exception e) {
                log.warn(
                        "Failed to store MFA challenge in Redis, falling back to local memory: {}",
                        e.getMessage());
            }
        }

        return localFallback.createChallenge(userId, action, effectiveFactor, effectiveTtl);
    }

    @Override
    public Optional<MfaChallenge> findChallenge(String ticketId) {
        if (ticketId == null || ticketId.isBlank()) {
            return Optional.empty();
        }

        if (redisTemplate != null) {
            try {
                String raw = redisTemplate.opsForValue().get(KEY_PREFIX + ticketId);
                if (raw == null || raw.isBlank()) {
                    return Optional.empty();
                }
                JsonNode node = objectMapper.readTree(raw);
                Instant expiresAt = Instant.ofEpochMilli(node.path("expiresAt").asLong(0));
                MfaChallenge challenge =
                        new MfaChallenge(
                                node.path("ticketId").asText(ticketId),
                                node.path("userId").asText(),
                                node.path("action").asText(),
                                MfaFactor.valueOf(node.path("factor").asText(MfaFactor.ANY.name())),
                                expiresAt);
                if (challenge.isExpired()) {
                    redisTemplate.delete(KEY_PREFIX + ticketId);
                    return Optional.empty();
                }
                return Optional.of(challenge);
            } catch (Exception e) {
                log.warn(
                        "Failed to load MFA challenge from Redis, checking local fallback: {}",
                        e.getMessage());
            }
        }

        return localFallback.findChallenge(ticketId);
    }

    @Override
    public void consumeChallenge(String ticketId) {
        if (ticketId == null || ticketId.isBlank()) {
            return;
        }
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(KEY_PREFIX + ticketId);
            } catch (Exception e) {
                log.warn("Failed to delete MFA challenge from Redis: {}", e.getMessage());
            }
        }
        localFallback.consumeChallenge(ticketId);
    }
}
