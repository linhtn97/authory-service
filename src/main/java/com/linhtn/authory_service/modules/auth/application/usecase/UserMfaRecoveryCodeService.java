package com.linhtn.authory_service.modules.auth.application.usecase;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linhtn.authory_service.modules.auth.application.port.in.UserMfaRecoveryCodeUseCase;
import com.linhtn.authory_service.modules.auth.domain.model.UserMfaRecoveryCode;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRecoveryCodeRepository;

@Service
public class UserMfaRecoveryCodeService implements UserMfaRecoveryCodeUseCase {

    private static final int CODE_COUNT = 8;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserMfaRecoveryCodeRepository recoveryCodeRepository;

    public UserMfaRecoveryCodeService(UserMfaRecoveryCodeRepository recoveryCodeRepository) {
        this.recoveryCodeRepository = recoveryCodeRepository;
    }

    @Override
    @Transactional
    public List<String> generateRecoveryCodes(UUID userId) {
        // Remove prior unused recovery codes
        recoveryCodeRepository.deleteByUserId(userId);

        List<String> rawCodes = new ArrayList<>(CODE_COUNT);
        List<UserMfaRecoveryCode> entities = new ArrayList<>(CODE_COUNT);

        for (int i = 0; i < CODE_COUNT; i++) {
            String code = generateRandomCode();
            rawCodes.add(code);

            String hash = hashRecoveryCode(normalizeCode(code));
            entities.add(
                    UserMfaRecoveryCode.builder()
                            .userId(userId)
                            .codeHash(hash)
                            .used(false)
                            .createdAt(LocalDateTime.now())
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

        Optional<UserMfaRecoveryCode> match =
                recoveryCodeRepository.findByUserIdAndCodeHashAndUsedFalse(userId, hash);

        if (match.isEmpty()) {
            return false;
        }

        UserMfaRecoveryCode code = match.get();
        code.setUsed(true);
        code.setUsedAt(LocalDateTime.now());
        recoveryCodeRepository.save(code);
        return true;
    }

    private String normalizeCode(String code) {
        return code == null ? "" : code.trim().replace("-", "").toUpperCase();
    }

    @Override
    @Transactional(readOnly = true)
    public long countRemainingCodes(UUID userId) {
        return recoveryCodeRepository.findAllByUserIdAndUsedFalse(userId).size();
    }

    private String generateRandomCode() {
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 8; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        // Format as XXXX-XXXX
        return sb.substring(0, 4) + "-" + sb.substring(4);
    }

    private String hashRecoveryCode(String rawCode) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawCode.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
