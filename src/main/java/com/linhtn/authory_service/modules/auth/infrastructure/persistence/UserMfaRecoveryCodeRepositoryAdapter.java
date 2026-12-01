package com.linhtn.authory_service.modules.auth.infrastructure.persistence;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.linhtn.authory_service.modules.auth.domain.model.UserMfaRecoveryCode;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRecoveryCodeRepository;
import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.entity.UserMfaRecoveryCodeEntity;
import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.repository.UserMfaRecoveryCodeJpaRepository;
import com.linhtn.authory_service.modules.auth.infrastructure.persistence.mapper.UserMfaRecoveryCodeEntityMapper;

@Repository
public class UserMfaRecoveryCodeRepositoryAdapter implements UserMfaRecoveryCodeRepository {

    private final UserMfaRecoveryCodeJpaRepository jpaRepository;

    public UserMfaRecoveryCodeRepositoryAdapter(UserMfaRecoveryCodeJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public UserMfaRecoveryCode save(UserMfaRecoveryCode recoveryCode) {
        UserMfaRecoveryCodeEntity entity = UserMfaRecoveryCodeEntityMapper.toEntity(recoveryCode);
        return UserMfaRecoveryCodeEntityMapper.toDomain(jpaRepository.save(entity));
    }

    @Override
    public List<UserMfaRecoveryCode> saveAll(List<UserMfaRecoveryCode> recoveryCodes) {
        List<UserMfaRecoveryCodeEntity> entities =
                recoveryCodes.stream().map(UserMfaRecoveryCodeEntityMapper::toEntity).toList();
        return jpaRepository.saveAll(entities).stream()
                .map(UserMfaRecoveryCodeEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<UserMfaRecoveryCode> findAllByUserIdAndUsedFalse(UUID userId) {
        return jpaRepository.findAllByUserIdAndUsedFalse(userId).stream()
                .map(UserMfaRecoveryCodeEntityMapper::toDomain)
                .toList();
    }

    @Override
    public Optional<UserMfaRecoveryCode> findByUserIdAndCodeHashAndUsedFalse(
            UUID userId, String codeHash) {
        return jpaRepository
                .findByUserIdAndCodeHashAndUsedFalse(userId, codeHash)
                .map(UserMfaRecoveryCodeEntityMapper::toDomain);
    }

    @Override
    public int markAsUsedIfUnused(UUID userId, String codeHash, LocalDateTime usedAt) {
        return jpaRepository.markAsUsedIfUnused(userId, codeHash, usedAt);
    }

    @Override
    public void deleteByUserId(UUID userId) {
        jpaRepository.deleteByUserId(userId);
    }
}
