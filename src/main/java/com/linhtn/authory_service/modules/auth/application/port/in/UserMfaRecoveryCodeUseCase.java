package com.linhtn.authory_service.modules.auth.application.port.in;

import java.util.List;
import java.util.UUID;

public interface UserMfaRecoveryCodeUseCase {

    List<String> generateRecoveryCodes(UUID userId);

    boolean verifyAndConsumeRecoveryCode(UUID userId, String recoveryCode);

    long countRemainingCodes(UUID userId);

    void deleteByUserId(UUID userId);
}
