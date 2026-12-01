package com.linhtn.authory_service.modules.auth.application.usecase;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.regex.Pattern;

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
import com.linhtn.authory_service.modules.auth.infrastructure.security.MfaSecretEncryptor;
import com.linhtn.authory_service.modules.user.application.dto.result.UserGetResult;
import com.linhtn.authory_service.modules.user.application.port.in.UserGetUseCase;
import com.linhtn.security_mfa.autoconfiguration.SecurityMfaProperties;
import com.linhtn.security_mfa.model.MfaChallenge;
import com.linhtn.security_mfa.model.MfaFactor;
import com.linhtn.security_mfa.model.TotpSecret;
import com.linhtn.security_mfa.port.MfaChallengeStore;
import com.linhtn.security_mfa.port.MfaReplayStore;
import com.linhtn.security_mfa.port.MfaSecretProvider;
import com.linhtn.security_mfa.port.MfaTokenService;
import com.linhtn.security_mfa.port.TotpService;
import com.linhtn.web.i18n.MessageResolver;

@Service
public class UserMfaService implements UserMfaUseCase, MfaSecretProvider {

    private static final String TOTP_TYPE = "TOTP";
    private static final Pattern SAFE_ACTION_PATTERN = Pattern.compile("^[A-Za-z0-9:_-]{1,100}$");

    private final UserMfaRepository userMfaRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final UserGetUseCase userGetUseCase;
    private final UserMfaRecoveryCodeUseCase recoveryCodeUseCase;
    private final PasswordEncoder passwordEncoder;
    private final MessageResolver i18nHelper;
    private final TotpService totpService;
    private final MfaTokenService mfaTokenService;
    private final MfaChallengeStore mfaChallengeStore;
    private final MfaReplayStore mfaReplayStore;
    private final SecurityMfaProperties mfaProperties;
    private final MfaSecretEncryptor secretEncryptor;

    @Autowired
    public UserMfaService(
            UserMfaRepository userMfaRepository,
            UserCredentialRepository userCredentialRepository,
            UserGetUseCase userGetUseCase,
            UserMfaRecoveryCodeUseCase recoveryCodeUseCase,
            PasswordEncoder passwordEncoder,
            MessageResolver i18nHelper,
            TotpService totpService,
            MfaTokenService mfaTokenService,
            MfaChallengeStore mfaChallengeStore,
            MfaReplayStore mfaReplayStore,
            SecurityMfaProperties mfaProperties,
            MfaSecretEncryptor secretEncryptor) {
        this.userMfaRepository = userMfaRepository;
        this.userCredentialRepository = userCredentialRepository;
        this.userGetUseCase = userGetUseCase;
        this.recoveryCodeUseCase = recoveryCodeUseCase;
        this.passwordEncoder = passwordEncoder;
        this.i18nHelper = i18nHelper;
        this.totpService = totpService;
        this.mfaTokenService = mfaTokenService;
        this.mfaChallengeStore = mfaChallengeStore;
        this.mfaReplayStore = mfaReplayStore;
        this.mfaProperties = mfaProperties;
        this.secretEncryptor = secretEncryptor;
    }

    @Override
    @Transactional
    public MfaSetupResult setupMfa(UUID userId) {
        Optional<UserMfa> existingOpt = userMfaRepository.findByUserIdAndMfaType(userId, TOTP_TYPE);
        if (existingOpt.isPresent() && Boolean.TRUE.equals(existingOpt.get().getEnabled())) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_ALREADY_ENABLED.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_ALREADY_ENABLED.getMessage()));
        }

        UserGetResult user = userGetUseCase.execute(userId);
        String issuer =
                (mfaProperties != null
                                && mfaProperties.getIssuer() != null
                                && !mfaProperties.getIssuer().isBlank())
                        ? mfaProperties.getIssuer()
                        : "Authory";
        TotpSecret totpSecret = totpService.generateSecret(user.getEmail(), issuer);

        UserMfa userMfa =
                existingOpt.orElseGet(
                        () -> UserMfa.builder().userId(userId).mfaType(TOTP_TYPE).build());

        userMfa.setSecret(secretEncryptor.encrypt(totpSecret.base32Secret()));
        userMfa.setEnabled(false);
        userMfaRepository.save(userMfa);

        return MfaSetupResult.builder()
                .secretKey(totpSecret.base32Secret())
                .qrCodeUri(totpSecret.qrCodeUri())
                .build();
    }

    @Override
    @Transactional
    public List<String> enableMfa(UUID userId, String code) {
        UserMfa userMfa =
                userMfaRepository
                        .findByUserIdAndMfaType(userId, TOTP_TYPE)
                        .orElseThrow(
                                () ->
                                        new UserCredentialInvalidException(
                                                UserCredentialError.MFA_CODE_INVALID.name(),
                                                i18nHelper.getMessage(
                                                        UserCredentialError.MFA_CODE_INVALID
                                                                .getMessage())));

        if (Boolean.TRUE.equals(userMfa.getEnabled())) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_ALREADY_ENABLED.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_ALREADY_ENABLED.getMessage()));
        }

        String decryptedSecret = secretEncryptor.decrypt(userMfa.getSecret());
        if (decryptedSecret == null || decryptedSecret.isBlank()) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_CODE_INVALID.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_CODE_INVALID.getMessage()));
        }

        OptionalLong matchedStep = totpService.verifyTotpAndGetStep(decryptedSecret, code);
        if (matchedStep.isEmpty()) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_CODE_INVALID.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_CODE_INVALID.getMessage()));
        }

        if (!claimTotpStep(userId, matchedStep.getAsLong())) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_CODE_INVALID.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_CODE_INVALID.getMessage()));
        }

        LocalDateTime now = LocalDateTime.now();
        userMfa.setEnabled(true);
        userMfa.setConfirmedAt(now);
        userMfa.setLastUsedAt(now);
        userMfaRepository.save(userMfa);

        // Pre-generate emergency backup recovery codes and return plaintext once to caller
        return recoveryCodeUseCase.generateRecoveryCodes(userId);
    }

    @Override
    @Transactional
    public void disableMfa(UUID userId, String password, String code) {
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

        if (!isMfaEnabled(userId)) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_NOT_ENABLED.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_NOT_ENABLED.getMessage()));
        }

        if (!verifyTotp(userId, code)) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_CODE_INVALID.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_CODE_INVALID.getMessage()));
        }

        recoveryCodeUseCase.deleteByUserId(userId);
        userMfaRepository.deleteByUserIdAndMfaType(userId, TOTP_TYPE);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isMfaEnabled(UUID userId) {
        return userMfaRepository
                .findByUserIdAndMfaTypeAndEnabledTrue(userId, TOTP_TYPE)
                .isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public String getMfaSecret(UUID userId) {
        return userMfaRepository
                .findByUserIdAndMfaTypeAndEnabledTrue(userId, TOTP_TYPE)
                .map(UserMfa::getSecret)
                .map(secretEncryptor::decrypt)
                .orElse(null);
    }

    @Override
    @Transactional
    public boolean verifyTotp(UUID userId, String code) {
        if (code == null || code.isBlank()) {
            return false;
        }

        String trimmedCode = code.trim();

        // Always require active MFA enrollment before accepting either TOTP or recovery codes
        Optional<UserMfa> mfaOpt =
                userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, TOTP_TYPE);
        if (mfaOpt.isEmpty()) {
            return false;
        }

        // Try single-use recovery code if format is not a pure 6-to-8 digit TOTP
        if (trimmedCode.contains("-") || !trimmedCode.matches("^\\d{6,8}$")) {
            return recoveryCodeUseCase.verifyAndConsumeRecoveryCode(userId, trimmedCode);
        }

        UserMfa mfa = mfaOpt.get();
        String decryptedSecret = secretEncryptor.decrypt(mfa.getSecret());
        if (decryptedSecret == null || decryptedSecret.isBlank()) {
            return false;
        }

        OptionalLong matchedStep = totpService.verifyTotpAndGetStep(decryptedSecret, trimmedCode);
        if (matchedStep.isEmpty()) {
            return false;
        }

        if (!claimTotpStep(userId, matchedStep.getAsLong())) {
            return false;
        }

        mfa.setLastUsedAt(LocalDateTime.now());
        userMfaRepository.save(mfa);
        return true;
    }

    @Override
    public String issueStepUpToken(UUID userId, String action) {
        return issueStepUpToken(userId, action, null);
    }

    @Override
    public String issueStepUpToken(UUID userId, String action, String ticketId) {
        if (action == null
                || action.isBlank()
                || !SAFE_ACTION_PATTERN.matcher(action.trim()).matches()) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_CODE_INVALID.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_CODE_INVALID.getMessage()));
        }

        String cleanAction = action.trim();

        if (ticketId != null && !ticketId.isBlank()) {
            Optional<MfaChallenge> challengeOpt = mfaChallengeStore.findChallenge(ticketId.trim());
            if (challengeOpt.isEmpty()) {
                throw new UserCredentialInvalidException(
                        UserCredentialError.MFA_TICKET_INVALID.name(),
                        i18nHelper.getMessage(UserCredentialError.MFA_TICKET_INVALID.getMessage()));
            }
            MfaChallenge challenge = challengeOpt.get();
            if (challenge.isExpired()
                    || !userId.toString().equals(challenge.userId())
                    || !cleanAction.equals(challenge.action())) {
                throw new UserCredentialInvalidException(
                        UserCredentialError.MFA_TICKET_INVALID.name(),
                        i18nHelper.getMessage(UserCredentialError.MFA_TICKET_INVALID.getMessage()));
            }
            mfaChallengeStore.consumeChallenge(ticketId.trim());
        }

        Duration ttl = resolveTokenTtl();
        return mfaTokenService.issueToken(userId.toString(), cleanAction, MfaFactor.TOTP, ttl);
    }

    @Override
    public long getStepUpTokenTtlSeconds() {
        return resolveTokenTtl().toSeconds();
    }

    @Override
    public void consumeStepUpTicket(String ticketId) {
        if (ticketId != null && !ticketId.isBlank()) {
            mfaChallengeStore.consumeChallenge(ticketId.trim());
        }
    }

    @Override
    public String getTotpSecret(String userId) {
        try {
            return getMfaSecret(UUID.fromString(userId));
        } catch (Exception e) {
            return null;
        }
    }

    private boolean claimTotpStep(UUID userId, long step) {
        if (mfaReplayStore == null) {
            return true;
        }
        String replayKey = "totp:" + userId + ":" + step;
        return mfaReplayStore.markIfUnused(replayKey, totpService.getReplayProtectionTtl());
    }

    private Duration resolveTokenTtl() {
        if (mfaProperties != null
                && mfaProperties.getTokenTtl() != null
                && !mfaProperties.getTokenTtl().isNegative()
                && !mfaProperties.getTokenTtl().isZero()) {
            return mfaProperties.getTokenTtl();
        }
        return Duration.ofMinutes(5);
    }
}
