package com.linhtn.authory_service.modules.auth.infrastructure.persistence.mapper;

import com.linhtn.authory_service.modules.auth.domain.model.UserMfa;
import com.linhtn.authory_service.modules.auth.infrastructure.persistence.jpa.entity.UserMfaEntity;

public class UserMfaEntityMapper {

    private UserMfaEntityMapper() {
        throw new IllegalStateException("Utility class");
    }

    public static UserMfa toDomain(UserMfaEntity entity) {
        if (entity == null) {
            return null;
        }
        return UserMfa.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .mfaType(entity.getMfaType())
                .secret(entity.getSecret())
                .enabled(entity.getEnabled() != null ? entity.getEnabled() : false)
                .confirmedAt(entity.getConfirmedAt())
                .lastUsedAt(entity.getLastUsedAt())
                .version(entity.getVersion())
                .createdAt(entity.getCreatedAt())
                .createdBy(entity.getCreatedBy())
                .updatedAt(entity.getUpdatedAt())
                .updatedBy(entity.getUpdatedBy())
                .build();
    }

    public static UserMfaEntity toEntity(UserMfa domain) {
        if (domain == null) {
            return null;
        }
        UserMfaEntity entity = new UserMfaEntity();
        entity.setId(domain.getId());
        entity.setUserId(domain.getUserId());
        entity.setMfaType(domain.getMfaType() != null ? domain.getMfaType() : "TOTP");
        entity.setSecret(domain.getSecret());
        entity.setEnabled(domain.getEnabled() != null ? domain.getEnabled() : false);
        entity.setConfirmedAt(domain.getConfirmedAt());
        entity.setLastUsedAt(domain.getLastUsedAt());
        entity.setVersion(domain.getVersion());
        entity.setCreatedAt(domain.getCreatedAt());
        entity.setCreatedBy(domain.getCreatedBy());
        entity.setUpdatedAt(domain.getUpdatedAt());
        entity.setUpdatedBy(domain.getUpdatedBy());
        return entity;
    }
}
