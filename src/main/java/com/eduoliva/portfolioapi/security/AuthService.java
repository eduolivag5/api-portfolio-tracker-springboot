package com.eduoliva.portfolioapi.security;

import com.eduoliva.portfolioapi.dto.DeviceLoginRequest;
import com.eduoliva.portfolioapi.dto.LoginRequest;
import com.eduoliva.portfolioapi.dto.LoginResponse;
import com.eduoliva.portfolioapi.dto.PasskeyLoginRequest;
import com.eduoliva.portfolioapi.exception.InvalidCredentialsException;
import com.eduoliva.portfolioapi.exception.TooManyLoginAttemptsException;
import com.eduoliva.portfolioapi.exception.UntrustedDeviceLoginException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Login en dos pasos:
 * <ol>
 *   <li>La clave (la web tiene un unico usuario). Si no hay passkeys registradas, ya devuelve el token de acceso.</li>
 *   <li>Si las hay, devuelve un reto que hay que firmar con una de ellas (Face ID...) y el token llega
 *   al verificarlo en {@link #loginWithPasskey}.</li>
 * </ol>
 * Desde un dispositivo de confianza (ver {@link TrustedDeviceService}) la clave se sustituye por la firma del dispositivo.
 * Los fallos de cualquiera de los pasos cuentan para el bloqueo por IP.
 */
@Slf4j
@Service
public class AuthService {

    /** Unico usuario de la web: es el "sub" de los tokens. */
    public static final String OWNER = "propietario";

    private final AuthProperties properties;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final PasskeyService passkeyService;
    private final TrustedDeviceService trustedDeviceService;
    private final LoginAttemptLimiter limiter;

    public AuthService(AuthProperties properties, PasswordEncoder passwordEncoder, TokenService tokenService,
                       PasskeyService passkeyService, TrustedDeviceService trustedDeviceService, LoginAttemptLimiter limiter) {
        this.properties = properties;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.passkeyService = passkeyService;
        this.trustedDeviceService = trustedDeviceService;
        this.limiter = limiter;
        if (properties.passkeyRecovery()) {
            log.warn("AUTH_PASSKEY_RECOVERY=true: el login NO pide passkey. Quitalo en cuanto registres una nueva");
        }
    }

    public LoginResponse login(LoginRequest request, String clientIp) {
        checkNotLocked(clientIp);

        if (!passwordMatches(request.password())) {
            limiter.recordFailure(clientIp);
            throw new InvalidCredentialsException();
        }

        if (!properties.passkeyRecovery() && passkeyService.hasPasskeys()) {
            // El contador de fallos no se reinicia hasta completar tambien el segundo paso
            return LoginResponse.passkeyRequired(passkeyService.startLogin(OWNER));
        }
        limiter.recordSuccess(clientIp);
        return tokenService.issueAccessToken(OWNER);
    }

    public LoginResponse loginWithPasskey(PasskeyLoginRequest request, String clientIp) {
        checkNotLocked(clientIp);
        boolean trustDevice = request.device() != null && trustedDeviceService.isAvailable();
        if (trustDevice) {
            trustedDeviceService.validate(request.device()); // antes de gastar el reto
        }
        String username;
        try {
            username = passkeyService.finishLogin(request);
        } catch (PasskeyService.PasskeyVerificationException | TokenService.InvalidFlowTokenException e) {
            limiter.recordFailure(clientIp);
            throw new InvalidCredentialsException("No se ha podido verificar la passkey. Vuelve a iniciar sesion");
        }
        limiter.recordSuccess(clientIp);
        LoginResponse response = tokenService.issueAccessToken(username);
        return trustDevice ? response.withTrustedDevice(trustedDeviceService.trust(request.device())) : response;
    }

    /** Entrar desde un dispositivo de confianza, primer paso: el reto que firmaran el dispositivo y la passkey. */
    public LoginResponse startDeviceLogin(String deviceId, String clientIp) {
        checkNotLocked(clientIp);
        try {
            return LoginResponse.passkeyRequired(trustedDeviceService.startLogin(deviceId));
        } catch (TrustedDeviceService.UntrustedDeviceException e) {
            limiter.recordFailure(clientIp);
            throw new UntrustedDeviceLoginException();
        }
    }

    /** Entrar desde un dispositivo de confianza, segundo paso: verifica las dos firmas y da el token. */
    public LoginResponse loginWithDevice(DeviceLoginRequest request, String clientIp) {
        checkNotLocked(clientIp);
        String username;
        try {
            username = trustedDeviceService.finishLogin(request);
        } catch (TrustedDeviceService.UntrustedDeviceException e) {
            limiter.recordFailure(clientIp);
            throw new UntrustedDeviceLoginException();
        } catch (PasskeyService.PasskeyVerificationException | TokenService.InvalidFlowTokenException e) {
            limiter.recordFailure(clientIp);
            throw new InvalidCredentialsException("No se ha podido verificar la llave de acceso. Vuelve a intentarlo");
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
