package com.linhtn.authory_service.modules.auth.application.port.in;

import java.util.UUID;

import com.linhtn.authory_service.modules.auth.application.dto.result.MfaSetupResult;

public interface UserMfaUseCase {

    MfaSetupResult setupMfa(UUID userId);

    void enableMfa(UUID userId, String code);

    void disableMfa(UUID userId, String password);

    boolean isMfaEnabled(UUID userId);

    String getMfaSecret(UUID userId);

    boolean verifyTotp(UUID userId, String code);

    String issueStepUpToken(UUID userId, String action);

    void consumeStepUpTicket(String ticketId);
}
