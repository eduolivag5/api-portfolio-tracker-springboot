package com.eduoliva.portfolioapi.security;

import com.eduoliva.portfolioapi.dto.PasskeyLoginRequest;
import com.eduoliva.portfolioapi.dto.StepUpResponse;
import com.eduoliva.portfolioapi.exception.StepUpRequiredException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Reautenticacion ("step-up") para acciones sensibles: anadir o eliminar passkeys exige firmar en ese momento
 * con una de las passkeys registradas, no basta con tener la sesion abierta. Asi, quien consiga una sesion
 * (movil desbloqueado, token robado...) no puede registrar su propia passkey para seguir entrando despues.
 * <p>
 * No se exige mientras no haya passkeys (el alta de la primera solo necesita la sesion) ni en modo rescate
 * (AUTH_PASSKEY_RECOVERY=true), que existe justo para poder registrar una nueva si se pierden todas.
 */
@Service
public class StepUpService {

    /** Margen para completar la accion tras confirmar (p. ej. escribir el nombre de la nueva passkey). */
    static final Duration STEP_UP_TTL = Duration.ofMinutes(5);

    private final PasskeyService passkeyService;
    private final TokenService tokenService;
    private final AuthProperties properties;

    public StepUpService(PasskeyService passkeyService, TokenService tokenService, AuthProperties properties) {
        this.passkeyService = passkeyService;
        this.tokenService = tokenService;
        this.properties = properties;
    }

    /** Primer paso: el reto que hay que firmar, o la confirmacion directa si no hace falta passkey. */
    public StepUpResponse start(String username) {
        if (!isRequired()) {
            return StepUpResponse.granted(tokenService.issueStepUpToken(username, STEP_UP_TTL));
        }
        return StepUpResponse.passkeyRequired(passkeyService.startAssertion(TokenService.USE_PASSKEY_STEP_UP, username));
    }

    /** Segundo paso: verifica la firma y devuelve el token de un solo uso para la accion. */
    public StepUpResponse finish(String username, PasskeyLoginRequest request) {
        String subject;
        try {
            subject = passkeyService.verifyAssertion(request, TokenService.USE_PASSKEY_STEP_UP);
        } catch (PasskeyService.PasskeyVerificationException | TokenService.InvalidFlowTokenException e) {
            throw new StepUpRequiredException("No se ha podido verificar la llave de acceso. Vuelve a intentarlo");
        }
        if (!username.equals(subject)) {
            throw new StepUpRequiredException();
        }
        return StepUpResponse.granted(tokenService.issueStepUpToken(username, STEP_UP_TTL));
    }

    /**
     * Exige (y gasta) una confirmacion reciente antes de una accion sensible.
     *
     * @throws StepUpRequiredException si hace falta y no hay token, o no es valido, caducado o ya usado
     */
    public void require(String username, String stepUpToken) {
        if (!isRequired()) {
            return;
        }
        if (stepUpToken == null || stepUpToken.isBlank()) {
            throw new StepUpRequiredException();
        }
        Jwt jwt;
        try {
            jwt = tokenService.consumeFlowToken(stepUpToken, TokenService.USE_STEP_UP);
        } catch (TokenService.InvalidFlowTokenException e) {
            throw new StepUpRequiredException("La confirmación ha caducado o ya se usó. Vuelve a confirmar con tu llave de acceso");
        }
        if (!username.equals(jwt.getSubject())) {
            throw new StepUpRequiredException();
        }
    }

    private boolean isRequired() {
        return !properties.passkeyRecovery() && passkeyService.hasPasskeys();
    }
}
