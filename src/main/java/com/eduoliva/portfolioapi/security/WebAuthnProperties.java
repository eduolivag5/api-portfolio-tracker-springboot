package com.eduoliva.portfolioapi.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Passkeys (WebAuthn) como segundo factor del login (prefijo {@code app.webauthn}).
 * Una passkey queda ligada al dominio de la web (rpId): la de produccion no sirve en local ni al reves.
 *
 * @param rpId    dominio de la web del frontend, sin protocolo ni puerto (WEBAUTHN_RP_ID)
 * @param rpName  nombre que muestra el sistema al crear la passkey
 * @param origins origenes exactos desde los que se aceptan las passkeys (WEBAUTHN_ORIGINS)
 */
@Validated
@ConfigurationProperties("app.webauthn")
public record WebAuthnProperties(
        @NotBlank String rpId,
        @NotBlank String rpName,
        @NotEmpty List<String> origins) {
}
