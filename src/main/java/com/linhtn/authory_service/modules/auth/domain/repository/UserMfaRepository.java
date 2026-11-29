package com.linhtn.authory_service.modules.auth.domain.repository;

import java.util.Optional;
import java.util.UUID;

import com.linhtn.authory_service.modules.auth.domain.model.UserMfa;

public interface UserMfaRepository {
    UserMfa save(UserMfa userMfa);

    Optional<UserMfa> findByUserIdAndMfaType(UUID userId, String mfaType);

    Optional<UserMfa> findByUserIdAndMfaTypeAndEnabledTrue(UUID userId, String mfaType);

    void deleteByUserIdAndMfaType(UUID userId, String mfaType);
}
