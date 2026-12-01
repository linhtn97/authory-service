package com.linhtn.authory_service.modules.auth.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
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

import com.linhtn.authory_service.config.security.config.SecurityProperties;
import com.linhtn.authory_service.modules.auth.domain.model.UserMfa;
import com.linhtn.authory_service.modules.auth.domain.model.UserMfaRecoveryCode;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRecoveryCodeRepository;
import com.linhtn.authory_service.modules.auth.domain.repository.UserMfaRepository;
import com.linhtn.authory_service.modules.auth.exception.unchecked.UserCredentialInvalidException;
import com.linhtn.web.i18n.MessageResolver;

@ExtendWith(MockitoExtension.class)
class UserMfaRecoveryCodeServiceTest {

    @Mock private UserMfaRecoveryCodeRepository recoveryCodeRepository;
    @Mock private UserMfaRepository userMfaRepository;
    @Mock private MessageResolver i18nHelper;

    private UserMfaRecoveryCodeService service;

    @BeforeEach
    void setUp() {
        SecurityProperties properties = new SecurityProperties();
        SecurityProperties.MfaConfig mfaConfig = new SecurityProperties.MfaConfig();
        mfaConfig.setRecoveryPepper("test-hmac-pepper-secret");
        properties.setMfa(mfaConfig);

        service =
                new UserMfaRecoveryCodeService(
                        recoveryCodeRepository, userMfaRepository, properties, i18nHelper);
    }

    @Test
    @DisplayName("Should reject generating recovery codes when MFA is not enabled")
    void shouldRejectGenerationWhenMfaNotEnabled() {
        UUID userId = UUID.randomUUID();
        when(userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP"))
                .thenReturn(Optional.empty());
        when(i18nHelper.getMessage(anyString())).thenReturn("MFA not enabled");

        assertThatThrownBy(() -> service.generateRecoveryCodes(userId))
                .isInstanceOf(UserCredentialInvalidException.class);
    }

    @Test
    @DisplayName("Should populate non-null userMfaId on all generated recovery codes")
    @SuppressWarnings("unchecked")
    void shouldPopulateUserMfaIdOnGeneratedCodes() {
        UUID userId = UUID.randomUUID();
        UUID mfaId = UUID.randomUUID();
        when(userMfaRepository.findByUserIdAndMfaTypeAndEnabledTrue(userId, "TOTP"))
                .thenReturn(
                        Optional.of(
                                UserMfa.builder().id(mfaId).userId(userId).enabled(true).build()));

        List<String> rawCodes = service.generateRecoveryCodes(userId);

        assertThat(rawCodes).hasSize(8);
        ArgumentCaptor<List<UserMfaRecoveryCode>> captor = ArgumentCaptor.forClass(List.class);
        verify(recoveryCodeRepository).saveAll(captor.capture());

        List<UserMfaRecoveryCode> saved = captor.getValue();
        assertThat(saved).hasSize(8);
        assertThat(saved)
                .allSatisfy(
                        code -> {
                            assertThat(code.getUserMfaId()).isEqualTo(mfaId);
                            assertThat(code.getUserId()).isEqualTo(userId);
                            assertThat(code.getCodeHash()).hasSize(64);
                            assertThat(code.getUsed()).isFalse();
                        });
    }

    @Test
    @DisplayName("Should atomically consume recovery code via markAsUsedIfUnused")
    void shouldAtomicallyConsumeRecoveryCode() {
        UUID userId = UUID.randomUUID();
        when(recoveryCodeRepository.markAsUsedIfUnused(
                        eq(userId), anyString(), any(LocalDateTime.class)))
                .thenReturn(1)
                .thenReturn(0);

        assertThat(service.verifyAndConsumeRecoveryCode(userId, "ABCD-EFGH")).isTrue();
        assertThat(service.verifyAndConsumeRecoveryCode(userId, "ABCD-EFGH")).isFalse();
    }
}
