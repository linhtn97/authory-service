package com.linhtn.authory_service.modules.auth.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.linhtn.authory_service.modules.auth.domain.model.UserMfaRecoveryCode;

public interface UserMfaRecoveryCodeRepository {
    UserMfaRecoveryCode save(UserMfaRecoveryCode recoveryCode);

    List<UserMfaRecoveryCode> saveAll(List<UserMfaRecoveryCode> recoveryCodes);

    List<UserMfaRecoveryCode> findAllByUserIdAndUsedFalse(UUID userId);

    Optional<UserMfaRecoveryCode> findByUserIdAndCodeHashAndUsedFalse(UUID userId, String codeHash);

    void deleteByUserId(UUID userId);
}
