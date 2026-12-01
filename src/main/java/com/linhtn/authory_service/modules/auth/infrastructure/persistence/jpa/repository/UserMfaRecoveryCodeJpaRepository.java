package com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.entity.UserMfaRecoveryCodeEntity;

@Repository
public interface UserMfaRecoveryCodeJpaRepository
        extends JpaRepository<UserMfaRecoveryCodeEntity, UUID> {
    List<UserMfaRecoveryCodeEntity> findAllByUserIdAndUsedFalse(UUID userId);

    Optional<UserMfaRecoveryCodeEntity> findByUserIdAndCodeHashAndUsedFalse(
            UUID userId, String codeHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "UPDATE UserMfaRecoveryCodeEntity r SET r.used = true, r.usedAt = :usedAt "
                    + "WHERE r.userId = :userId AND r.codeHash = :codeHash AND r.used = false")
    int markAsUsedIfUnused(
            @Param("userId") UUID userId,
            @Param("codeHash") String codeHash,
            @Param("usedAt") LocalDateTime usedAt);

    void deleteByUserId(UUID userId);
}
