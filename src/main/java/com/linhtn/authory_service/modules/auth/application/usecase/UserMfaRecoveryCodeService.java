package com.linhtn.authory_service.modules.auth.application.usecase;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linhtn.authory_service.config.security.config.SecurityProperties;
import com.linhtn.authory_service.modules.auth.application.port.in.UserMfaRecoveryCodeUseCase;
import com.linhtn.authory_service.modules.auth.domain.model.UserMfa;
import com.linhtn.authory_service.modules.auth.domain.model.UserMfaRecoveryCode;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRecoveryCodeRepository;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRepository;
import com.linhtn.authory_service.modules.auth.exception.error.UserCredentialError;
import com.linhtn.authory_service.modules.auth.exception.unchecked.UserCredentialInvalidException;
import com.linhtn.web.i18n.MessageResolver;

@Service
public class UserMfaRecoveryCodeService implements UserMfaRecoveryCodeUseCase {

    private static final int CODE_COUNT = 8;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserMfaRecoveryCodeRepository recoveryCodeRepository;
    private final UserMfaRepository userMfaRepository;
    private final MessageResolver i18nHelper;
    private final byte[] pepperKey;

    public UserMfaRecoveryCodeService(
            UserMfaRecoveryCodeRepository recoveryCodeRepository,
            UserMfaRepository userMfaRepository,
            SecurityProperties securityProperties,
            MessageResolver i18nHelper) {
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.userMfaRepository = userMfaRepository;
        this.i18nHelper = i18nHelper;
        this.pepperKey = resolvePepperKey(securityProperties);
    }

    @Override
    @Transactional
    public List<String> generateRecoveryCodes(UUID userId) {
        UserMfa activeMfa =
                userMfaRepository
                        .findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP")
                        .orElseThrow(
                                () ->
                                        new UserCredentialInvalidException(
                                                UserCredentialError.MFA_NOT_ENABLED.name(),
                                                i18nHelper.getMessage(
                                                        UserCredentialError.MFA_NOT_ENABLED
                                                                .getMessage())));

        // Remove prior recovery codes
        recoveryCodeRepository.deleteByUserId(userId);

        List<String> rawCodes = new ArrayList<>(CODE_COUNT);
        List<UserMfaRecoveryCode> entities = new ArrayList<>(CODE_COUNT);
        LocalDateTime now = LocalDateTime.now();

        for (int i = 0; i < CODE_COUNT; i++) {
            String code = generateRandomCode();
            rawCodes.add(code);

            String hash = hashRecoveryCode(normalizeCode(code));
            entities.add(
                    UserMfaRecoveryCode.builder()
                            .userMfaId(activeMfa.getId())
                            .userId(userId)
                            .codeHash(hash)
                            .used(false)
                            .createdAt(now)
                            .build());
        }

        recoveryCodeRepository.saveAll(entities);
        return rawCodes;
    }

    @Override
    @Transactional
    public boolean verifyAndConsumeRecoveryCode(UUID userId, String recoveryCode) {
        if (recoveryCode == null || recoveryCode.isBlank()) {
            return false;
        }

        String normalizedCode = normalizeCode(recoveryCode);
        String hash = hashRecoveryCode(normalizedCode);

        // Atomic conditional UPDATE prevents concurrent double-spend of a single-use recovery code
        int updated = recoveryCodeRepository.markAsUsedIfUnused(userId, hash, LocalDateTime.now());
        return updated == 1;
    }

    @Override
    @Transactional(readOnly = true)
    public long countRemainingCodes(UUID userId) {
        return recoveryCodeRepository.findAllByUserIdAndUsedFalse(userId).size();
    }

    @Override
    @Transactional
    public void deleteByUserId(UUID userId) {
        recoveryCodeRepository.deleteByUserId(userId);
    }

    private String normalizeCode(String code) {
        return code == null ? "" : code.trim().replace("-", "").toUpperCase();
    }

    private String generateRandomCode() {
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        // Format as XXXX-XXXX
        return sb.substring(0, 4) + "-" + sb.substring(4);
    }

    private String hashRecoveryCode(String normalizedCode) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(pepperKey, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(normalizedCode.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to compute recovery code HMAC", e);
        }
    }

    private static byte[] resolvePepperKey(SecurityProperties securityProperties) {
        if (securityProperties != null
                && securityProperties.getMfa() != null
                && securityProperties.getMfa().getRecoveryPepper() != null
                && !securityProperties.getMfa().getRecoveryPepper().isBlank()) {
            return securityProperties.getMfa().getRecoveryPepper().getBytes(StandardCharsets.UTF_8);
        }
        if (securityProperties != null
                && securityProperties.getJwt() != null
                && securityProperties.getJwt().getSecretKey() != null
                && !securityProperties.getJwt().getSecretKey().isBlank()) {
            return securityProperties.getJwt().getSecretKey().getBytes(StandardCharsets.UTF_8);
        }
        throw new IllegalStateException(
                "authory-server-impl.mfa.recovery-pepper must be configured");
    }
}
