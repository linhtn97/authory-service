package com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.entity.UserMfaRecoveryCodeEntity;

@Repository
public interface UserMfaRecoveryCodeJpaRepository
        extends JpaRepository<UserMfaRecoveryCodeEntity, UUID> {
    List<UserMfaRecoveryCodeEntity> findAllByUserIdAndUsedFalse(UUID userId);

    Optional<UserMfaRecoveryCodeEntity> findByUserIdAndCodeHashAndUsedFalse(
            UUID userId, String codeHash);

    void deleteByUserId(UUID userId);
}
