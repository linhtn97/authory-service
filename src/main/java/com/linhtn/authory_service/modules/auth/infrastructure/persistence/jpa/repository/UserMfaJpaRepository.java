package com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.entity.UserMfaEntity;

@Repository
public interface UserMfaJpaRepository extends JpaRepository<UserMfaEntity, UUID> {
    Optional<UserMfaEntity> findByUserIdAndMfaType(UUID userId, String mfaType);

    Optional<UserMfaEntity> findByUserIdAndMfaTypeAndEnabledTrue(UUID userId, String mfaType);

    void deleteByUserIdAndMfaType(UUID userId, String mfaType);
}
