package com.linhtn.authory_service.modules.auth.domain.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.linhtn.authory_service.modules.auth.domain.model.UserMfaRecoveryCode;

public interface UserMfaRecoveryCodeRepository {
    UserMfaRecoveryCode save(UserMfaRecoveryCode recoveryCode);

    List<UserMfaRecoveryCode> saveAll(List<UserMfaRecoveryCode> recoveryCodes);

    List<UserMfaRecoveryCode> findAllByUserIdAndUsedFalse(UUID userId);

    Optional<UserMfaRecoveryCode> findByUserIdAndCodeHashAndUsedFalse(UUID userId, String codeHash);

    int markAsUsedIfUnused(UUID userId, String codeHash, LocalDateTime usedAt);

    void deleteByUserId(UUID userId);
}
