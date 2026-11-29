package com.linhtn.authory_service.modules.auth.domain.model;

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
public class UserMfa {
    private UUID id;
    private UUID userId;
    @Builder.Default private String mfaType = "TOTP";
    private String secret;
    @Builder.Default private Boolean enabled = false;
    private LocalDateTime confirmedAt;
    private LocalDateTime lastUsedAt;
    private Long version;
    private LocalDateTime createdAt;
    private UUID createdBy;
    private LocalDateTime updatedAt;
    private UUID updatedBy;

    public boolean isTotp() {
        return "TOTP".equalsIgnoreCase(mfaType);
    }
}
