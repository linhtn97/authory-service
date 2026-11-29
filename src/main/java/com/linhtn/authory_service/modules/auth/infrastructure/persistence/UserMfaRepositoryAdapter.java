package com.linhtn.authory_service.modules.auth.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.linhtn.authory_service.modules.auth.domain.model.UserMfa;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRepository;
import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.entity.UserMfaEntity;
import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.repository.UserMfaJpaRepository;
import com.linhtn.authory_service.modules.auth.infrastructure.persistence.mapper.UserMfaEntityMapper;

@Repository
public class UserMfaRepositoryAdapter implements UserMfaRepository {

    private final UserMfaJpaRepository userMfaJpaRepository;

    public UserMfaRepositoryAdapter(UserMfaJpaRepository userMfaJpaRepository) {
        this.userMfaJpaRepository = userMfaJpaRepository;
    }

    @Override
    public UserMfa save(UserMfa userMfa) {
        UserMfaEntity entity = UserMfaEntityMapper.toEntity(userMfa);
        UserMfaEntity saved = userMfaJpaRepository.save(entity);
        return UserMfaEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<UserMfa> findByUserIdAndMfaType(UUID userId, String mfaType) {
        return userMfaJpaRepository
                .findByUserIdAndMfaType(userId, mfaType != null ? mfaType : "TOTP")
                .map(UserMfaEntityMapper::toDomain);
    }

    @Override
    public Optional<UserMfa> findByUserIdAndMfaTypeAndEnabledTrue(UUID userId, String mfaType) {
        return userMfaJpaRepository
                .findByUserIdAndMfaTypeAndEnabledTrue(userId, mfaType != null ? mfaType : "TOTP")
                .map(UserMfaEntityMapper::toDomain);
    }

    @Override
    public void deleteByUserIdAndMfaType(UUID userId, String mfaType) {
        userMfaJpaRepository.deleteByUserIdAndMfaType(userId, mfaType != null ? mfaType : "TOTP");
    }
}
