package com.linhtn.authory_service.modules.auth.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.linhtn.authory_service.modules.auth.application.dto.result.MfaSetupResult;
import com.linhtn.authory_service.modules.auth.application.port.in.UserMfaRecoveryCodeUseCase;
import com.linhtn.authory_service.modules.auth.domain.model.UserCredential;
import com.linhtn.authory_service.modules.auth.domain.model.UserMfa;
import com.linhtn.authory_service.modules.auth.domain.repository.UserCredentialRepository;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRepository;
import com.linhtn.authory_service.modules.auth.exception.unchecked.UserCredentialInvalidException;
import com.linhtn.authory_service.modules.auth.infrastructure.security.MfaSecretEncryptor;
import com.linhtn.authory_service.modules.user.application.dto.result.UserGetResult;
import com.linhtn.authory_service.modules.user.application.port.in.UserGetUseCase;
import com.linhtn.security_mfa.autoconfiguration.SecurityMfaProperties;
import com.linhtn.security_mfa.context.MfaVerificationContext;
import com.linhtn.security_mfa.model.MfaChallenge;
import com.linhtn.security_mfa.model.MfaFactor;
import com.linhtn.security_mfa.port.MfaChallengeStore;
import com.linhtn.security_mfa.port.MfaReplayStore;
import com.linhtn.security_mfa.port.MfaTokenService;
import com.linhtn.security_mfa.port.TotpService;
import com.linhtn.security_mfa.service.DefaultMfaVerifier;
import com.linhtn.security_mfa.service.DefaultTotpService;
import com.linhtn.security_mfa.service.HmacStepUpTokenService;
import com.linhtn.security_mfa.service.InMemoryMfaChallengeStore;
import com.linhtn.security_mfa.service.InMemoryMfaReplayStore;
import com.linhtn.web.i18n.MessageResolver;

@ExtendWith(MockitoExtension.class)
class UserMfaServiceTest {

    private static final String SHARED_SECRET =
            "authory-test-shared-step-up-hmac-secret-at-least-32-bytes!";

    @Mock private UserMfaRepository userMfaRepository;
    @Mock private UserCredentialRepository userCredentialRepository;
    @Mock private UserGetUseCase userGetUseCase;
    @Mock private UserMfaRecoveryCodeUseCase recoveryCodeUseCase;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private MessageResolver i18nHelper;

    private TotpService totpService;
    private MfaTokenService mfaTokenService;
    private MfaChallengeStore challengeStore;
    private MfaReplayStore replayStore;
    private MfaSecretEncryptor secretEncryptor;
    private UserMfaService service;

    @BeforeEach
    void setUp() {
        SecurityMfaProperties properties = new SecurityMfaProperties();
        properties.setSecret(SHARED_SECRET);
        properties.setIssuer("Authory");
        properties.setTokenTtl(Duration.ofMinutes(5));

        totpService = new DefaultTotpService("Authory", 6, 30, 1);
        mfaTokenService = new HmacStepUpTokenService(SHARED_SECRET, Duration.ofMinutes(5), null);
        challengeStore = new InMemoryMfaChallengeStore();
        replayStore = new InMemoryMfaReplayStore();
        secretEncryptor = new MfaSecretEncryptor("test-encryption-key-for-aes-256-gcm");

        service =
                new UserMfaService(
                        userMfaRepository,
                        userCredentialRepository,
                        userGetUseCase,
                        recoveryCodeUseCase,
                        passwordEncoder,
                        i18nHelper,
                        totpService,
                        mfaTokenService,
                        challengeStore,
                        replayStore,
                        properties,
                        secretEncryptor);
    }

    @Test
    @DisplayName("Should reject setupMfa when MFA is already enabled")
    void shouldRejectSetupWhenAlreadyEnabled() {
        UUID userId = UUID.randomUUID();
        UserMfa existing = UserMfa.builder().userId(userId).enabled(true).secret("enc").build();
        when(userMfaRepository.findByUserIdAndMfaType(userId, "TOTP"))
                .thenReturn(Optional.of(existing));
        when(i18nHelper.getMessage(anyString())).thenReturn("MFA already enabled");

        assertThatThrownBy(() -> service.setupMfa(userId))
                .isInstanceOf(UserCredentialInvalidException.class);
        verify(userMfaRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should encrypt TOTP secret at rest during setupMfa")
    void shouldEncryptSecretOnSetup() {
        UUID userId = UUID.randomUUID();
        when(userMfaRepository.findByUserIdAndMfaType(userId, "TOTP")).thenReturn(Optional.empty());
        when(userGetUseCase.execute(userId))
                .thenReturn(UserGetResult.builder().id(userId).email("alice@example.com").build());

        MfaSetupResult result = service.setupMfa(userId);

        ArgumentCaptor<UserMfa> captor = ArgumentCaptor.forClass(UserMfa.class);
        verify(userMfaRepository).save(captor.capture());

        String storedSecret = captor.getValue().getSecret();
        assertThat(storedSecret).startsWith("enc:v1:");
        assertThat(storedSecret).isNotEqualTo(result.getSecretKey());
        assertThat(secretEncryptor.decrypt(storedSecret)).isEqualTo(result.getSecretKey());
    }

    @Test
    @DisplayName("Should return generated recovery codes on enableMfa and prevent TOTP replay")
    void shouldReturnRecoveryCodesOnEnableAndPreventReplay() {
        UUID userId = UUID.randomUUID();
        String rawSecret =
                totpService.generateSecret("alice@example.com", "Authory").base32Secret();
        String validCode = totpService.generateCode(rawSecret, Instant.now());

        UserMfa pending =
                UserMfa.builder()
                        .id(UUID.randomUUID())
                        .userId(userId)
                        .mfaType("TOTP")
                        .secret(secretEncryptor.encrypt(rawSecret))
                        .enabled(false)
                        .build();

        when(userMfaRepository.findByUserIdAndMfaType(userId, "TOTP"))
                .thenReturn(Optional.of(pending));
        when(recoveryCodeUseCase.generateRecoveryCodes(userId))
                .thenReturn(List.of("AAAA-BBBB", "CCCC-DDDD"));

        List<String> codes = service.enableMfa(userId, validCode);

        assertThat(codes).containsExactly("AAAA-BBBB", "CCCC-DDDD");
        assertThat(pending.getEnabled()).isTrue();

        // Immediate replay of the same TOTP code must be rejected
        when(userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP"))
                .thenReturn(Optional.of(pending));
        assertThat(service.verifyTotp(userId, validCode)).isFalse();
    }

    @Test
    @DisplayName(
            "Should delete user_mfa and recovery codes on disableMfa without setting null secret")
    void shouldDeleteMfaAndRecoveryCodesOnDisable() {
        UUID userId = UUID.randomUUID();
        String rawSecret =
                totpService.generateSecret("alice@example.com", "Authory").base32Secret();
        String validCode = totpService.generateCode(rawSecret, Instant.now());
        UserMfa active =
                UserMfa.builder()
                        .id(UUID.randomUUID())
                        .userId(userId)
                        .mfaType("TOTP")
                        .secret(secretEncryptor.encrypt(rawSecret))
                        .enabled(true)
                        .build();

        when(userCredentialRepository.findByUserId(userId))
                .thenReturn(
                        Optional.of(
                                UserCredential.builder()
                                        .userId(userId)
                                        .password("hashed")
                                        .build()));
        when(passwordEncoder.matches("Password123!", "hashed")).thenReturn(true);
        when(userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP"))
                .thenReturn(Optional.of(active));

        service.disableMfa(userId, "Password123!", validCode);

        verify(recoveryCodeUseCase).deleteByUserId(userId);
        verify(userMfaRepository).deleteByUserIdAndMfaType(userId, "TOTP");
    }

    @Test
    @DisplayName(
            "Should reject recovery codes when MFA is disabled and trim whitespace on valid TOTP")
    void shouldRejectRecoveryCodesWhenDisabledAndTrimWhitespace() {
        UUID userId = UUID.randomUUID();
        when(userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP"))
                .thenReturn(Optional.empty());

        assertThat(service.verifyTotp(userId, "AAAA-BBBB")).isFalse();
        verify(recoveryCodeUseCase, never()).verifyAndConsumeRecoveryCode(any(), any());

        String rawSecret =
                totpService.generateSecret("alice@example.com", "Authory").base32Secret();
        String validCode = totpService.generateCode(rawSecret, Instant.now());
        UserMfa active =
                UserMfa.builder()
                        .id(UUID.randomUUID())
                        .userId(userId)
                        .mfaType("TOTP")
                        .secret(secretEncryptor.encrypt(rawSecret))
                        .enabled(true)
                        .build();
        when(userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP"))
                .thenReturn(Optional.of(active));

        assertThat(service.verifyTotp(userId, "  " + validCode + "  ")).isTrue();
    }

    @Test
    @DisplayName(
            "Should validate ticketId, reject wildcard action, and issue token verifiable by DefaultMfaVerifier")
    void shouldIssueStepUpTokenCompatibleWithSecurityMfaVerifier() {
        UUID userId = UUID.randomUUID();
        when(i18nHelper.getMessage(anyString())).thenReturn("Invalid");

        assertThatThrownBy(() -> service.issueStepUpToken(userId, "*", null))
                .isInstanceOf(UserCredentialInvalidException.class);

        MfaChallenge challenge =
                challengeStore.createChallenge(
                        userId.toString(),
                        "PAYMENT_TRANSFER",
                        MfaFactor.TOTP,
                        Duration.ofMinutes(5));

        String token = service.issueStepUpToken(userId, "PAYMENT_TRANSFER", challenge.ticketId());

        assertThat(challengeStore.findChallenge(challenge.ticketId())).isEmpty();

        DefaultMfaVerifier verifier =
                new DefaultMfaVerifier(mfaTokenService, totpService, service, replayStore);
        MfaVerificationContext ctx =
                verifier.verify(userId.toString(), "PAYMENT_TRANSFER", MfaFactor.TOTP, token);

        assertThat(ctx.userId()).isEqualTo(userId.toString());
        assertThat(ctx.action()).isEqualTo("PAYMENT_TRANSFER");
        assertThat(ctx.factor()).isEqualTo(MfaFactor.TOTP);
    }
}
