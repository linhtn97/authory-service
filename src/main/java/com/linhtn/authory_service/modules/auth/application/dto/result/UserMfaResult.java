package com.linhtn.authory_service.modules.auth.application.dto.result;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserMfaResult {
    private UUID id;
    private UUID userId;
    private String mfaType;
    private String secret;
    private Boolean enabled;
    private LocalDateTime confirmedAt;
    private LocalDateTime lastUsedAt;
    private LocalDateTime createdAt;
    private UUID createdBy;
    private LocalDateTime updatedAt;
    private UUID updatedBy;
}
