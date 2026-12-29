package com.eduoliva.portfolioapi.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * Resultado de un paso del login. Si {@code status} es AUTHENTICATED trae el token de acceso;
 * si es PASSKEY_REQUIRED, falta confirmar con una passkey (Face ID...) usando {@code passkey}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginResponse(
        @Schema(description = "AUTHENTICATED o PASSKEY_REQUIRED") Status status,
        @Schema(description = "JWT para la cabecera Authorization: Bearer <token>") String token,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "Momento en que caduca el token (UTC)") Instant expiresAt,
        @Schema(description = "Segundo paso pendiente: reto que hay que firmar con una passkey") PasskeyOptions.LoginChallenge passkey,
        @Schema(description = "Solo si se pidio recordar el dispositivo") TrustedDeviceGrant trustedDevice) {

    public enum Status { AUTHENTICATED, PASSKEY_REQUIRED }

    public static LoginResponse authenticated(String token, Instant expiresAt) {
        return new LoginResponse(Status.AUTHENTICATED, token, "Bearer", expiresAt, null, null);
    }

    public static LoginResponse passkeyRequired(PasskeyOptions.LoginChallenge challenge) {
        return new LoginResponse(Status.PASSKEY_REQUIRED, null, null, null, challenge, null);
    }

    public LoginResponse withTrustedDevice(TrustedDeviceGrant grant) {
        return new LoginResponse(status, token, tokenType, expiresAt, passkey, grant);
    }
}
