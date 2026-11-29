package com.linhtn.authory_service.modules.auth.application.usecase;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linhtn.authory_service.modules.auth.application.dto.result.MfaSetupResult;
import com.linhtn.authory_service.modules.auth.application.port.in.UserMfaRecoveryCodeUseCase;
import com.linhtn.authory_service.modules.auth.application.port.in.UserMfaUseCase;
import com.linhtn.authory_service.modules.auth.domain.model.UserCredential;
import com.linhtn.authory_service.modules.auth.domain.model.UserMfa;
import com.linhtn.authory_service.modules.auth.domain.repository.UserCredentialRepository;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRepository;
import com.linhtn.authory_service.modules.auth.exception.error.UserCredentialError;
import com.linhtn.authory_service.modules.auth.exception.unchecked.UserCredentialInvalidException;
import com.linhtn.authory_service.modules.auth.exception.unchecked.UserCredentialNotFoundException;
import com.linhtn.authory_service.modules.user.application.dto.result.UserGetResult;
import com.linhtn.authory_service.modules.user.application.port.in.UserGetUseCase;
import com.linhtn.security_mfa.model.MfaFactor;
import com.linhtn.security_mfa.model.TotpSecret;
import com.linhtn.security_mfa.port.MfaSecretProvider;
import com.linhtn.security_mfa.port.MfaTokenService;
import com.linhtn.security_mfa.port.TotpService;
import com.linhtn.security_mfa.service.DefaultTotpService;
import com.linhtn.security_mfa.service.HmacStepUpTokenService;
import com.linhtn.web.i18n.MessageResolver;

@Service
public class UserMfaService implements UserMfaUseCase, MfaSecretProvider {

    private static final String APP_NAME = "Authory";

    private final UserMfaRepository userMfaRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final UserGetUseCase userGetUseCase;
    private final UserMfaRecoveryCodeUseCase recoveryCodeUseCase;
    private final PasswordEncoder passwordEncoder;
    private final MessageResolver i18nHelper;
    private final TotpService totpService;
    private final MfaTokenService mfaTokenService;

    @Autowired
    public UserMfaService(
            UserMfaRepository userMfaRepository,
            UserCredentialRepository userCredentialRepository,
            UserGetUseCase userGetUseCase,
            UserMfaRecoveryCodeUseCase recoveryCodeUseCase,
            PasswordEncoder passwordEncoder,
            MessageResolver i18nHelper) {
        this.userMfaRepository = userMfaRepository;
        this.userCredentialRepository = userCredentialRepository;
        this.userGetUseCase = userGetUseCase;
        this.recoveryCodeUseCase = recoveryCodeUseCase;
        this.passwordEncoder = passwordEncoder;
        this.i18nHelper = i18nHelper;
        this.totpService = new DefaultTotpService();
        this.mfaTokenService =
                new HmacStepUpTokenService(
                        "authory-cluster-wide-step-up-hmac-secret-min-256-bits",
                        Duration.ofMinutes(5),
                        null);
    }

    @Override
    @Transactional
    public MfaSetupResult setupMfa(UUID userId) {
        UserGetResult user = userGetUseCase.execute(userId);
        TotpSecret totpSecret = totpService.generateSecret(user.getEmail(), APP_NAME);

        UserMfa userMfa =
                userMfaRepository
                        .findByUserIdAndMfaType(userId, "TOTP")
                        .orElseGet(() -> UserMfa.builder().userId(userId).mfaType("TOTP").build());

        userMfa.setSecret(totpSecret.base32Secret());
        userMfa.setEnabled(false);
        userMfaRepository.save(userMfa);

        return MfaSetupResult.builder()
                .secretKey(totpSecret.base32Secret())
                .qrCodeUri(totpSecret.qrCodeUri())
                .build();
    }

    @Override
    @Transactional
    public void enableMfa(UUID userId, String code) {
        UserMfa userMfa =
                userMfaRepository
                        .findByUserIdAndMfaType(userId, "TOTP")
                        .orElseThrow(
                                () ->
                                        new UserCredentialInvalidException(
                                                UserCredentialError.MFA_CODE_INVALID.name(),
                                                i18nHelper.getMessage(
                                                        UserCredentialError.MFA_CODE_INVALID
                                                                .getMessage())));

        if (userMfa.getSecret() == null || !totpService.verifyTotp(userMfa.getSecret(), code)) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_CODE_INVALID.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_CODE_INVALID.getMessage()));
        }

        userMfa.setEnabled(true);
        userMfa.setConfirmedAt(LocalDateTime.now());
        userMfa.setLastUsedAt(LocalDateTime.now());
        userMfaRepository.save(userMfa);

        // Pre-generate emergency backup recovery codes
        recoveryCodeUseCase.generateRecoveryCodes(userId);
    }

    @Override
    @Transactional
    public void disableMfa(UUID userId, String password) {
        UserCredential credential =
                userCredentialRepository
                        .findByUserId(userId)
                        .orElseThrow(
                                () ->
                                        new UserCredentialNotFoundException(
                                                UserCredentialError.USER_CREDENTIAL_NOT_FOUND
                                                        .name(),
                                                i18nHelper.getMessage(
                                                        UserCredentialError
                                                                .USER_CREDENTIAL_NOT_FOUND
                                                                .getMessage())));

        if (!passwordEncoder.matches(password, credential.getPassword())) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.USER_CREDENTIAL_INVALID.name(),
                    i18nHelper.getMessage(
                            UserCredentialError.USER_CREDENTIAL_INVALID.getMessage()));
        }

        userMfaRepository
                .findByUserIdAndMfaType(userId, "TOTP")
                .ifPresent(
                        mfa -> {
                            mfa.setEnabled(false);
                            mfa.setSecret(null);
                            userMfaRepository.save(mfa);
                        });
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isMfaEnabled(UUID userId) {
        return userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP").isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public String getMfaSecret(UUID userId) {
        return userMfaRepository
                .findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP")
                .map(UserMfa::getSecret)
                .orElse(null);
    }

    @Override
    @Transactional
    public boolean verifyTotp(UUID userId, String code) {
        if (code == null || code.isBlank()) {
            return false;
        }

        // Try single-use recovery code first if format is not pure 6-digit TOTP
        if (code.contains("-") || code.length() > 6) {
            return recoveryCodeUseCase.verifyAndConsumeRecoveryCode(userId, code);
        }

        Optional<UserMfa> mfaOpt =
                userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP");
        if (mfaOpt.isEmpty()) {
            return false;
        }

        UserMfa mfa = mfaOpt.get();
        boolean valid = totpService.verifyTotp(mfa.getSecret(), code);
        if (valid) {
            mfa.setLastUsedAt(LocalDateTime.now());
            userMfaRepository.save(mfa);
        }
        return valid;
    }

    @Override
    public String issueStepUpToken(UUID userId, String action) {
        return mfaTokenService.issueToken(
                userId.toString(), action, MfaFactor.TOTP, Duration.ofMinutes(5));
    }

    @Override
    public void consumeStepUpTicket(String ticketId) {
        // No-op for stateless tokens or handled via Redis cache blacklist if configured
    }

    @Override
    public String getTotpSecret(String userId) {
        try {
            return getMfaSecret(UUID.fromString(userId));
        } catch (Exception e) {
            return null;
        }
    }
}
