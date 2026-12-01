package com.linhtn.authory_service.modules.auth.representation.rest.controller;

import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linhtn.authory_service.config.security.util.CurrentPrincipalUtil;
import com.linhtn.authory_service.modules.auth.application.port.in.UserAuthenticationUseCase;
import com.linhtn.authory_service.modules.auth.application.port.in.UserMfaRecoveryCodeUseCase;
import com.linhtn.authory_service.modules.auth.application.port.in.UserMfaUseCase;
import com.linhtn.authory_service.modules.auth.exception.error.UserCredentialError;
import com.linhtn.authory_service.modules.auth.exception.unchecked.UserCredentialInvalidException;
import com.linhtn.authory_service.modules.auth.representation.rest.dto.request.MfaDisableRequest;
import com.linhtn.authory_service.modules.auth.representation.rest.dto.request.MfaEnableRequest;
import com.linhtn.authory_service.modules.auth.representation.rest.dto.request.MfaStepUpRequest;
import com.linhtn.authory_service.modules.auth.representation.rest.dto.request.MfaVerifyRequest;
import com.linhtn.authory_service.modules.auth.representation.rest.dto.response.AuthLoginResponse;
import com.linhtn.authory_service.modules.auth.representation.rest.dto.response.MfaEnableResponse;
import com.linhtn.authory_service.modules.auth.representation.rest.dto.response.MfaSetupResponse;
import com.linhtn.authory_service.modules.auth.representation.rest.dto.response.MfaStepUpResponse;
import com.linhtn.authory_service.modules.auth.representation.rest.mapper.AuthRestMapper;
import com.linhtn.security_core.annotation.PublicEndpoint;
import com.linhtn.security_mfa.annotation.RequireMfa;
import com.linhtn.web.i18n.MessageResolver;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(
        name = "Multi-Factor Authentication (MFA/2FA)",
        description =
                "RFC 6238 TOTP setup, QR code generation, enablement, disablement, and challenge verification")
@RestController
@RequestMapping("/api/v1/auth/mfa")
public class MfaController {

    private final UserAuthenticationUseCase userAuthenticationUseCase;
    private final UserMfaUseCase userMfaUseCase;
    private final UserMfaRecoveryCodeUseCase recoveryCodeUseCase;
    private final MessageResolver i18nHelper;

    public MfaController(
            UserAuthenticationUseCase userAuthenticationUseCase,
            UserMfaUseCase userMfaUseCase,
            UserMfaRecoveryCodeUseCase recoveryCodeUseCase,
            MessageResolver i18nHelper) {
        this.userAuthenticationUseCase = userAuthenticationUseCase;
        this.userMfaUseCase = userMfaUseCase;
        this.recoveryCodeUseCase = recoveryCodeUseCase;
        this.i18nHelper = i18nHelper;
    }

    @Operation(
            summary = "Perform Step-Up MFA authentication",
            description =
                    "Validates the TOTP or emergency recovery code for an authenticated caller and issues a signed step-up token for sensitive downstream actions.",
            security = @SecurityRequirement(name = "BearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Step-up verified, token issued"),
        @ApiResponse(responseCode = "400", description = "Invalid code, ticket, or action"),
        @ApiResponse(responseCode = "401", description = "Unauthorized"),
        @ApiResponse(responseCode = "429", description = "Rate limit exceeded (10 req/min)")
    })
    @PostMapping("/step-up")
    public ResponseEntity<MfaStepUpResponse> stepUp(@Valid @RequestBody MfaStepUpRequest request) {
        UUID currentUserId = CurrentPrincipalUtil.getId();

        boolean valid = userMfaUseCase.verifyTotp(currentUserId, request.getCode());
        if (!valid) {
            throw new UserCredentialInvalidException(
                    UserCredentialError.MFA_CODE_INVALID.name(),
                    i18nHelper.getMessage(UserCredentialError.MFA_CODE_INVALID.getMessage()));
        }

        String stepUpToken =
                userMfaUseCase.issueStepUpToken(
                        currentUserId, request.getAction(), request.getTicketId());
        return ResponseEntity.ok(
                MfaStepUpResponse.builder()
                        .mfaToken(stepUpToken)
                        .expiresIn(userMfaUseCase.getStepUpTokenTtlSeconds())
                        .action(request.getAction().trim())
                        .build());
    }

    @Operation(
            summary = "Generate fresh emergency backup recovery codes",
            description =
                    "Requires step-up verification. Invalidates old codes and generates 8 new single-use backup recovery codes.",
            security = @SecurityRequirement(name = "BearerAuth"))
    @PostMapping("/recovery/generate")
    @RequireMfa(action = "MFA_RECOVERY_REGENERATE", singleUse = true)
    public ResponseEntity<List<String>> generateRecoveryCodes() {
        UUID currentUserId = CurrentPrincipalUtil.getId();
        return ResponseEntity.ok(recoveryCodeUseCase.generateRecoveryCodes(currentUserId));
    }

    @Operation(
            summary = "Count remaining unused emergency backup recovery codes",
            security = @SecurityRequirement(name = "BearerAuth"))
    @GetMapping("/recovery/count")
    public ResponseEntity<Long> countRecoveryCodes() {
        UUID currentUserId = CurrentPrincipalUtil.getId();
        return ResponseEntity.ok(recoveryCodeUseCase.countRemainingCodes(currentUserId));
    }

    @Operation(
            summary = "Verify MFA TOTP code during login challenge",
            description =
                    "Validates the 6-digit TOTP or recovery code against the single-use temporary mfaToken issued during primary login.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "MFA verified, tokens issued"),
        @ApiResponse(responseCode = "400", description = "Invalid TOTP code or expired MFA token"),
        @ApiResponse(responseCode = "429", description = "Rate limit exceeded (10 req/min)")
    })
    @PostMapping("/verify")
    @PublicEndpoint
    public ResponseEntity<AuthLoginResponse> verifyMfa(
            @Valid @RequestBody MfaVerifyRequest request, HttpServletRequest httpRequest) {
        var result =
                userAuthenticationUseCase.verifyMfa(
                        request.getMfaToken(),
                        request.getCode(),
                        getClientIp(httpRequest),
                        httpRequest.getHeader("User-Agent"));
        return ResponseEntity.ok(AuthRestMapper.toResponse(result));
    }

    @Operation(
            summary = "Setup MFA / 2FA secret and QR code URI",
            description =
                    "Generates a Base32 TOTP secret and otpauth:// URI for authenticator apps. Rejected if MFA is already enabled.",
            security = @SecurityRequirement(name = "BearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "MFA secret and QR code URI generated"),
        @ApiResponse(responseCode = "400", description = "MFA is already enabled"),
        @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PostMapping("/setup")
    public ResponseEntity<MfaSetupResponse> setupMfa() {
        UUID currentUserId = CurrentPrincipalUtil.getId();
        var result = userAuthenticationUseCase.setupMfa(currentUserId);
        return ResponseEntity.ok(AuthRestMapper.toMfaSetupResponse(result));
    }

    @Operation(
            summary = "Enable MFA after confirming TOTP code",
            description =
                    "Validates the first TOTP code from the authenticator app, activates MFA enforcement, and returns one-time backup recovery codes.",
            security = @SecurityRequirement(name = "BearerAuth"))
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "MFA enabled successfully with one-time recovery codes"),
        @ApiResponse(
                responseCode = "400",
                description = "Invalid verification code or MFA already enabled"),
        @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PostMapping("/enable")
    public ResponseEntity<MfaEnableResponse> enableMfa(
            @Valid @RequestBody MfaEnableRequest request) {
        UUID currentUserId = CurrentPrincipalUtil.getId();
        List<String> recoveryCodes =
                userAuthenticationUseCase.enableMfa(currentUserId, request.getCode());
        return ResponseEntity.ok(MfaEnableResponse.builder().recoveryCodes(recoveryCodes).build());
    }

    @Operation(
            summary = "Disable MFA with password and MFA code confirmation",
            description =
                    "Disables MFA enforcement and purges backup recovery codes upon validating account password and a valid TOTP or recovery code.",
            security = @SecurityRequirement(name = "BearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "MFA disabled successfully"),
        @ApiResponse(
                responseCode = "400",
                description = "Password or MFA verification failed, or MFA not enabled"),
        @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PostMapping("/disable")
    public ResponseEntity<Void> disableMfa(@Valid @RequestBody MfaDisableRequest request) {
        UUID currentUserId = CurrentPrincipalUtil.getId();
        userAuthenticationUseCase.disableMfa(
                currentUserId, request.getPassword(), request.getCode());
        return ResponseEntity.noContent().build();
    }

    private String getClientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) {
            return xf.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
