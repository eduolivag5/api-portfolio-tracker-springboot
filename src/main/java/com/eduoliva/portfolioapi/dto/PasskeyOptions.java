package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Opciones de WebAuthn que el frontend pasa a {@code navigator.credentials.create/get}.
 * Siguen el formato JSON de WebAuthn: los binarios (challenge, ids) van en Base64URL.
 */
public final class PasskeyOptions {

    private PasskeyOptions() {
    }

    /** Segundo paso del login: el frontend firma el reto con la passkey y lo envia con {@code flowToken}. */
    public record LoginChallenge(
            @Schema(description = "Token de un solo uso (5 min) para POST /api/auth/login/passkey") String flowToken,
            Request options) {
    }

    /** Alta de una passkey: el frontend la crea con estas opciones y la envia con {@code flowToken}. */
    public record RegistrationChallenge(
            @Schema(description = "Token de un solo uso (5 min) para POST /api/auth/passkeys") String flowToken,
            Creation options) {
    }

    /** PublicKeyCredentialRequestOptions (navigator.credentials.get). */
    public record Request(String challenge, String rpId, long timeout, String userVerification,
                          List<Descriptor> allowCredentials) {
    }

    /** PublicKeyCredentialCreationOptions (navigator.credentials.create). */
    public record Creation(String challenge, RelyingParty rp, User user, List<PubKeyCredParam> pubKeyCredParams,
                           long timeout, String attestation, AuthenticatorSelection authenticatorSelection,
                           List<Descriptor> excludeCredentials) {
    }

    public record RelyingParty(String id, String name) {
    }

    public record User(String id, String name, String displayName) {
    }

    public record PubKeyCredParam(String type, long alg) {
    }

    public record AuthenticatorSelection(String residentKey, String userVerification) {
    }

    /** Passkey ya registrada: para pedir esa (login) o no volver a crearla en el mismo dispositivo (alta). */
    public record Descriptor(String type, String id, List<String> transports) {
    }
}
