package com.eduoliva.portfolioapi.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Confirmacion de una accion sensible (anadir o eliminar passkeys). Si {@code status} es GRANTED trae el token
 * que hay que enviar en la cabecera X-Step-Up; si es PASSKEY_REQUIRED, falta firmar {@code passkey} con una passkey.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StepUpResponse(
        @Schema(description = "GRANTED o PASSKEY_REQUIRED") Status status,
        @Schema(description = "Token de un solo uso para la cabecera X-Step-Up (caduca en pocos minutos)") String stepUpToken,
        @Schema(description = "Reto pendiente que hay que firmar con una passkey") PasskeyOptions.LoginChallenge passkey) {

    public enum Status { GRANTED, PASSKEY_REQUIRED }

    public static StepUpResponse granted(String stepUpToken) {
        return new StepUpResponse(Status.GRANTED, stepUpToken, null);
    }

    public static StepUpResponse passkeyRequired(PasskeyOptions.LoginChallenge challenge) {
        return new StepUpResponse(Status.PASSKEY_REQUIRED, null, challenge);
    }
}
