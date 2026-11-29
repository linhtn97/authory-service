package com.linhtn.authory_service.modules.auth.application.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;

import com.linhtn.authory_service.config.auditor.AuditMapperConfig;
import com.linhtn.authory_service.modules.auth.application.dto.result.UserMfaResult;
import com.linhtn.authory_service.modules.auth.domain.model.UserMfa;

@Mapper(componentModel = "spring", config = AuditMapperConfig.class)
public abstract class UserMfaApplicationMapper {
    public abstract UserMfaResult toDto(UserMfa entity);

    public abstract UserMfa toEntity(UserMfaResult dto);

    public abstract void fillEntity(@MappingTarget UserMfa entity, UserMfaResult dto);
}
