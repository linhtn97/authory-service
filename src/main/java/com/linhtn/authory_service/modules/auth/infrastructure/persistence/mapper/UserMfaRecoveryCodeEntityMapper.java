package com.linhtn.authory_service.modules.auth.infrastructure.persistence.mapper;

import com.linhtn.authory_service.modules.auth.domain.model.UserMfaRecoveryCode;
import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.entity.UserMfaRecoveryCodeEntity;

public class UserMfaRecoveryCodeEntityMapper {

    private UserMfaRecoveryCodeEntityMapper() {
        throw new IllegalStateException("Utility class");
    }

    public static UserMfaRecoveryCode toDomain(UserMfaRecoveryCodeEntity entity) {
        if (entity == null) {
            return null;
        }
        return UserMfaRecoveryCode.builder()
                .id(entity.getId())
                .userMfaId(entity.getUserMfaId())
                .userId(entity.getUserId())
                .codeHash(entity.getCodeHash())
                .used(entity.getUsed() != null ? entity.getUsed() : false)
                .usedAt(entity.getUsedAt())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    public static UserMfaRecoveryCodeEntity toEntity(UserMfaRecoveryCode domain) {
        if (domain == null) {
            return null;
        }
        UserMfaRecoveryCodeEntity entity = new UserMfaRecoveryCodeEntity();
        entity.setId(domain.getId());
        entity.setUserMfaId(domain.getUserMfaId());
        entity.setUserId(domain.getUserId());
        entity.setCodeHash(domain.getCodeHash());
        entity.setUsed(domain.getUsed() != null ? domain.getUsed() : false);
        entity.setUsedAt(domain.getUsedAt());
        entity.setCreatedAt(
                domain.getCreatedAt() != null
                        ? domain.getCreatedAt()
                        : java.time.LocalDateTime.now());
        return entity;
    }
}
