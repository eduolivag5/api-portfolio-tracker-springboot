package com.eduoliva.portfolioapi.security;

import com.eduoliva.portfolioapi.dto.LoginResponse;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Emite y lee los JWT de la API, todos firmados con AUTH_JWT_SECRET (HS256). Hay dos clases, segun el claim {@code token_use}:
 * <ul>
 *   <li>{@code access}: abre la API (cabecera Authorization). Es el unico que acepta el resto de endpoints.</li>
 *   <li>De un solo uso y pocos minutos, para un paso intermedio con passkey: {@code passkey_login} (segundo
 *   factor del login), {@code passkey_registration} (alta de una passkey) y {@code passkey_step_up} (confirmar
 *   una accion sensible). Llevan el reto (challenge) firmado, asi la API no tiene que guardarlo entre una
 *   peticion y la siguiente.</li>
 *   <li>{@code device_login}: como {@code passkey_login}, pero para entrar desde un dispositivo de confianza; lleva
 *   tambien el dispositivo ({@code device}), que tiene que firmar el mismo reto.</li>
 *   <li>{@code step_up}: de un solo uso, prueba de que el usuario acaba de confirmar con su passkey.</li>
 * </ul>
 */
@Component
public class TokenService {

    /** Emisor ("iss") de los tokens; se rechazan los que traigan otro. */
    public static final String ISSUER = "portfolio-api";
    public static final String CLAIM_USE = "token_use";
    public static final String CLAIM_CHALLENGE = "challenge";
    public static final String USE_ACCESS = "access";
    public static final String USE_PASSKEY_LOGIN = "passkey_login";
    public static final String USE_PASSKEY_REGISTRATION = "passkey_registration";
    /** Reto para entrar desde un dispositivo de confianza: firma del dispositivo y passkey, sin clave. */
    public static final String USE_DEVICE_LOGIN = "device_login";
    /** Dispositivo de confianza (deviceId) al que se emitio un reto {@link #USE_DEVICE_LOGIN}. */
    public static final String CLAIM_DEVICE = "device";
    /** Reto para confirmar con una passkey una accion sensible (reautenticacion o "step-up"). */
    public static final String USE_PASSKEY_STEP_UP = "passkey_step_up";
    /** Prueba de esa confirmacion: autoriza una unica accion sensible durante pocos minutos. */
    public static final String USE_STEP_UP = "step_up";

    private static final int MIN_SECRET_BYTES = 32;
    private static final Pattern BCRYPT_HASH = Pattern.compile("^\\$2[aby]?\\$\\d{2}\\$[./A-Za-z0-9]{53}$");

    private final Duration accessTokenTtl;
    private final JwtEncoder encoder;
    private final JwtDecoder accessDecoder;
    private final NimbusJwtDecoder flowDecoder;
    private final Clock clock = Clock.systemUTC();
    /** Identificadores (jti) de tokens de un solo uso ya gastados, hasta que caducan. */
    private final Map<String, Instant> usedFlowTokens = new ConcurrentHashMap<>();

    public TokenService(AuthProperties properties) {
        SecretKey key = signingKey(properties);
        this.accessTokenTtl = properties.tokenTtl();
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.accessDecoder = decoder(key, USE_ACCESS);
        this.flowDecoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        flowDecoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
    }

    /** Decodificador que usa Spring Security en todos los endpoints protegidos: solo tokens de acceso. */
    public JwtDecoder accessTokenDecoder() {
        return accessDecoder;
    }

    public LoginResponse issueAccessToken(String username) {
        Instant expiresAt = clock.instant().plus(accessTokenTtl);
        String token = encode(USE_ACCESS, username, expiresAt, Map.of());
        return LoginResponse.authenticated(token, expiresAt);
    }

    /** Token de un solo uso que lleva el reto de una operacion con passkey. */
    public String issueFlowToken(String use, String username, String challenge, Duration ttl) {
        return issueFlowToken(use, username, challenge, ttl, Map.of());
    }

    /** Igual, con claims adicionales (p. ej. el dispositivo de confianza). */
    public String issueFlowToken(String use, String username, String challenge, Duration ttl, Map<String, Object> extraClaims) {
        Map<String, Object> claims = new java.util.HashMap<>(extraClaims);
        claims.put(CLAIM_CHALLENGE, challenge);
        return encode(use, username, clock.instant().plus(ttl), claims);
    }

    /** Token de un solo uso que demuestra que el usuario acaba de confirmar con su passkey. */
    public String issueStepUpToken(String username, Duration ttl) {
        return encode(USE_STEP_UP, username, clock.instant().plus(ttl), Map.of());
    }

    /**
     * Lee un token de un solo uso y lo da por gastado (aunque luego falle la operacion: hay que volver a empezar).
     *
     * @throws InvalidFlowTokenException si no es valido, es de otra clase, ha caducado o ya se uso
     */
    public Jwt consumeFlowToken(String token, String expectedUse) {
        Jwt jwt;
        try {
            jwt = flowDecoder.decode(token);
        } catch (JwtException e) {
            throw new InvalidFlowTokenException();
        }
        if (!expectedUse.equals(jwt.getClaimAsString(CLAIM_USE)) || jwt.getId() == null || jwt.getExpiresAt() == null) {
            throw new InvalidFlowTokenException();
        }
        Instant now = clock.instant();
        usedFlowTokens.values().removeIf(expiry -> expiry.isBefore(now));
        if (usedFlowTokens.putIfAbsent(jwt.getId(), jwt.getExpiresAt()) != null) {
            throw new InvalidFlowTokenException();
        }
        return jwt;
    }

    /** Firma un conjunto de claims tal cual (los tests lo usan para fabricar tokens). */
    public String encode(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String encode(String use, String subject, Instant expiresAt, Map<String, Object> extraClaims) {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(subject)
                .issuedAt(clock.instant())
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim(CLAIM_USE, use);
        extraClaims.forEach(claims::claim);
        return encode(claims.build());
    }

    private static JwtDecoder decoder(SecretKey key, String requiredUse) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(ISSUER),
                new JwtClaimValidator<String>(CLAIM_USE, requiredUse::equals));
        decoder.setJwtValidator(validator);
        return decoder;
    }

    /** Clave HMAC de firma. Valida tambien el hash de la contrasena, para fallar al arrancar si algo esta mal. */
    private static SecretKey signingKey(AuthProperties properties) {
        if (!BCRYPT_HASH.matcher(properties.passwordHash()).matches()) {
            throw new IllegalStateException("AUTH_PASSWORD_HASH no es un hash BCrypt valido ($2y$12$... de 60 caracteres). "
                    + "Si usas docker compose, ponlo entre comillas simples en el .env para que no interprete los '$'");
        }
        byte[] secret;
        try {
            secret = Base64.getDecoder().decode(properties.jwtSecret());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("AUTH_JWT_SECRET debe estar en Base64 (genera uno con: openssl rand -base64 48)", e);
        }
        if (secret.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("AUTH_JWT_SECRET debe tener al menos " + MIN_SECRET_BYTES
                    + " bytes (genera uno con: openssl rand -base64 48)");
        }
        return new SecretKeySpec(secret, "HmacSHA256");
    }

    /** Token de un paso con passkey no valido, caducado o ya usado. */
    public static class InvalidFlowTokenException extends RuntimeException {
        public InvalidFlowTokenException() {
            super("La operacion ha caducado o ya se uso. Vuelve a empezar");
        }
    }
}
