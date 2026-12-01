package com.linhtn.authory_service.modules.auth.representation.rest.dto.response;

import java.util.List;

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
@Schema(description = "Response returned once when MFA is enabled, including backup recovery codes")
public class MfaEnableResponse {

    @Schema(description = "One-time emergency backup recovery codes (shown only once)")
    private List<String> recoveryCodes;
}
