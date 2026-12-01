package com.linhtn.authory_service.modules.auth.representation.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "Request to verify TOTP code or emergency backup code for a step-up token")
public class MfaStepUpRequest {

    @NotBlank(message = "Action identifier is required")
    @Pattern(regexp = "^[A-Za-z0-9:_-]{1,100}$", message = "error.data.invalid")
    @Schema(
            description = "Business action identifier requiring step-up authentication",
            example = "PAYMENT_TRANSFER")
    private String action;

    @NotBlank(message = "Verification code is required")
    @Schema(description = "6-digit TOTP code or single-use recovery code", example = "123456")
    private String code;

    @Schema(
            description = "Challenge ticket identifier, if issued by downstream service",
            example = "ch_987654321")
    private String ticketId;
}
