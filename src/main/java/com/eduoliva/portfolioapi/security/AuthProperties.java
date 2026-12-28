package com.eduoliva.portfolioapi.security;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Credenciales del usuario de la API y configuracion de los JWT (prefijo {@code app.auth}).
 * Si falta alguna, la aplicacion no arranca: nunca queda la API abierta por error.
 *
 * @param username          usuario (AUTH_USERNAME)
 * @param passwordHash      hash BCrypt de la contrasena (AUTH_PASSWORD_HASH), nunca la contrasena en claro
 * @param jwtSecret         clave de firma de los tokens en Base64, de al menos 32 bytes (AUTH_JWT_SECRET)
 * @param tokenTtl          validez de cada token
 * @param maxFailedAttempts intentos fallidos de login permitidos por IP antes de bloquearla
 * @param lockout           tiempo que dura el bloqueo, y ventana en la que se cuentan los fallos
 * @param passkeyRecovery   rescate: el login no pide passkey aunque haya alguna registrada (AUTH_PASSKEY_RECOVERY)
 */
@Validated
@ConfigurationProperties("app.auth")
public record AuthProperties(
        @NotBlank(message = "falta AUTH_USERNAME") String username,
        @NotBlank(message = "falta AUTH_PASSWORD_HASH") String passwordHash,
        @NotBlank(message = "falta AUTH_JWT_SECRET") String jwtSecret,
        @NotNull Duration tokenTtl,
        @Min(1) int maxFailedAttempts,
        @NotNull Duration lockout,
        boolean passkeyRecovery) {

    public AuthProperties {
        passwordHash = unquote(passwordHash);
        jwtSecret = unquote(jwtSecret);
    }

    /**
     * Quita las comillas que rodean el valor. En el .env el hash va entre comillas simples para que
     * docker compose no interprete sus '$', pero Spring, al leer el .env como properties, las conserva.
     */
    private static String unquote(String value) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        if (v.length() >= 2 && (v.startsWith("'") && v.endsWith("'") || v.startsWith("\"") && v.endsWith("\""))) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }
}
