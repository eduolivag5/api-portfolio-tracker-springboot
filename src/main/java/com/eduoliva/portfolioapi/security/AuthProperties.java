package com.eduoliva.portfolioapi.security;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Clave de acceso a la API y configuracion de los JWT (prefijo {@code app.auth}). La web tiene un unico usuario.
 * Si falta alguna, la aplicacion no arranca: nunca queda la API abierta por error.
 *
 * @param passwordHash      hash BCrypt de la clave (AUTH_PASSWORD_HASH), nunca la clave en claro
 * @param jwtSecret         clave de firma de los tokens en Base64, de al menos 32 bytes (AUTH_JWT_SECRET)
 * @param tokenTtl          validez de cada token
 * @param maxFailedAttempts intentos fallidos de login permitidos por IP antes de bloquearla
 * @param lockout           tiempo que dura el bloqueo, y ventana en la que se cuentan los fallos
 * @param passkeyRecovery   rescate: el login no pide passkey aunque haya alguna registrada (AUTH_PASSKEY_RECOVERY)
 * @param trustedDevices    permite recordar navegadores para entrar en ellos solo con la passkey (AUTH_TRUSTED_DEVICES)
 * @param trustedDeviceTtl  cuanto dura la confianza en un navegador desde que se recuerda (AUTH_TRUSTED_DEVICE_TTL)
 */
@Validated
@ConfigurationProperties("app.auth")
public record AuthProperties(
        @NotBlank(message = "falta AUTH_PASSWORD_HASH") String passwordHash,
        @NotBlank(message = "falta AUTH_JWT_SECRET") String jwtSecret,
        @NotNull Duration tokenTtl,
        @Min(1) int maxFailedAttempts,
        @NotNull Duration lockout,
        boolean passkeyRecovery,
        boolean trustedDevices,
        @NotNull Duration trustedDeviceTtl) {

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
