package com.eduoliva.portfolioapi.security;

import com.eduoliva.portfolioapi.dto.LoginRequest;
import com.eduoliva.portfolioapi.dto.LoginResponse;
import com.eduoliva.portfolioapi.dto.PasskeyLoginRequest;
import com.eduoliva.portfolioapi.exception.InvalidCredentialsException;
import com.eduoliva.portfolioapi.exception.TooManyLoginAttemptsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

/**
 * Login en dos pasos:
 * <ol>
 *   <li>Usuario y contrasena. Si no hay passkeys registradas, ya devuelve el token de acceso.</li>
 *   <li>Si las hay, devuelve un reto que hay que firmar con una de ellas (Face ID...) y el token llega
 *   al verificarlo en {@link #loginWithPasskey}.</li>
 * </ol>
 * Los fallos de cualquiera de los dos pasos cuentan para el bloqueo por IP.
 */
@Slf4j
@Service
public class AuthService {

    private final AuthProperties properties;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final PasskeyService passkeyService;
    private final LoginAttemptLimiter limiter;

    public AuthService(AuthProperties properties, PasswordEncoder passwordEncoder, TokenService tokenService,
                       PasskeyService passkeyService, LoginAttemptLimiter limiter) {
        this.properties = properties;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.passkeyService = passkeyService;
        this.limiter = limiter;
        if (properties.passkeyRecovery()) {
            log.warn("AUTH_PASSKEY_RECOVERY=true: el login NO pide passkey. Quitalo en cuanto registres una nueva");
        }
    }

    public LoginResponse login(LoginRequest request, String clientIp) {
        checkNotLocked(clientIp);

        // Se comprueban siempre las dos cosas, para no revelar por el tiempo de respuesta si el usuario existe
        boolean usernameOk = MessageDigest.isEqual(
                request.username().getBytes(StandardCharsets.UTF_8),
                properties.username().getBytes(StandardCharsets.UTF_8));
        boolean passwordOk = passwordMatches(request.password());
        if (!usernameOk || !passwordOk) {
            limiter.recordFailure(clientIp);
            throw new InvalidCredentialsException();
        }

        if (!properties.passkeyRecovery() && passkeyService.hasPasskeys()) {
            // El contador de fallos no se reinicia hasta completar tambien el segundo paso
            return LoginResponse.passkeyRequired(passkeyService.startLogin(properties.username()));
        }
        limiter.recordSuccess(clientIp);
        return tokenService.issueAccessToken(properties.username());
    }

    public LoginResponse loginWithPasskey(PasskeyLoginRequest request, String clientIp) {
        checkNotLocked(clientIp);
        String username;
        try {
            username = passkeyService.finishLogin(request);
        } catch (PasskeyService.PasskeyVerificationException | TokenService.InvalidFlowTokenException e) {
            limiter.recordFailure(clientIp);
            throw new InvalidCredentialsException("No se ha podido verificar la passkey. Vuelve a iniciar sesion");
        }
        limiter.recordSuccess(clientIp);
        return tokenService.issueAccessToken(username);
    }

    private void checkNotLocked(String clientIp) {
        Duration locked = limiter.remainingLockout(clientIp);
        if (!locked.isZero()) {
            throw new TooManyLoginAttemptsException(locked);
        }
    }

    private boolean passwordMatches(String password) {
        try {
            return passwordEncoder.matches(password, properties.passwordHash());
        } catch (IllegalArgumentException e) {
            return false; // p. ej. contrasena de mas de 72 bytes, que BCrypt no admite
        }
    }
}
