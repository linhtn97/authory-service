package com.linhtn.authory_service.modules.auth.representation.rest.dto.response;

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
@Schema(description = "Step-up authentication token issued upon successful verification")
public class MfaStepUpResponse {

    @Schema(
            description = "Cryptographically signed step-up token for X-MFA-Token header",
            example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IlNURVBfVVAifQ...")
    private String mfaToken;

    @Schema(description = "Token validity duration in seconds", example = "300")
    private long expiresIn;

    @Schema(description = "Verified action identifier", example = "PAYMENT_TRANSFER")
    private String action;
}
