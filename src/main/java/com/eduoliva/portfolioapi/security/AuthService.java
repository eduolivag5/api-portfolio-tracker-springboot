package com.eduoliva.portfolioapi.security;

import com.eduoliva.portfolioapi.dto.LoginRequest;
import com.eduoliva.portfolioapi.dto.LoginResponse;
import com.eduoliva.portfolioapi.exception.InvalidCredentialsException;
import com.eduoliva.portfolioapi.exception.TooManyLoginAttemptsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Comprueba usuario y contrasena y, si son correctos, emite un JWT firmado. */
@Service
public class AuthService {

    private final AuthProperties properties;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final LoginAttemptLimiter limiter;
    private final Clock clock = Clock.systemUTC();

    public AuthService(AuthProperties properties, PasswordEncoder passwordEncoder,
                       JwtEncoder jwtEncoder, LoginAttemptLimiter limiter) {
        this.properties = properties;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.limiter = limiter;
    }

    public LoginResponse login(LoginRequest request, String clientIp) {
        Duration locked = limiter.remainingLockout(clientIp);
        if (!locked.isZero()) {
            throw new TooManyLoginAttemptsException(locked);
        }

        // Se comprueban siempre las dos cosas, para no revelar por el tiempo de respuesta si el usuario existe
        boolean usernameOk = MessageDigest.isEqual(
                request.username().getBytes(StandardCharsets.UTF_8),
                properties.username().getBytes(StandardCharsets.UTF_8));
        boolean passwordOk = passwordMatches(request.password());
        if (!usernameOk || !passwordOk) {
            limiter.recordFailure(clientIp);
            throw new InvalidCredentialsException();
        }

        limiter.recordSuccess(clientIp);
        return issueToken(properties.username());
    }

    private boolean passwordMatches(String password) {
        try {
            return passwordEncoder.matches(password, properties.passwordHash());
        } catch (IllegalArgumentException e) {
            return false; // p. ej. contrasena de mas de 72 bytes, que BCrypt no admite
        }
    }

    private LoginResponse issueToken(String username) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.tokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.TOKEN_ISSUER)
                .subject(username)
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, "Bearer", expiresAt);
    }
}
