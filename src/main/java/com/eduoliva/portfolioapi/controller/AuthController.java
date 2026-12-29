package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.DeviceLoginOptionsRequest;
import com.eduoliva.portfolioapi.dto.DeviceLoginRequest;
import com.eduoliva.portfolioapi.dto.LoginRequest;
import com.eduoliva.portfolioapi.dto.LoginResponse;
import com.eduoliva.portfolioapi.dto.PasskeyLoginRequest;
import com.eduoliva.portfolioapi.dto.PasskeyOptions;
import com.eduoliva.portfolioapi.dto.PasskeyRegistrationRequest;
import com.eduoliva.portfolioapi.dto.PasskeyResponse;
import com.eduoliva.portfolioapi.dto.StepUpResponse;
import com.eduoliva.portfolioapi.dto.TrustedDeviceResponse;
import com.eduoliva.portfolioapi.security.AuthService;
import com.eduoliva.portfolioapi.security.PasskeyService;
import com.eduoliva.portfolioapi.security.StepUpService;
import com.eduoliva.portfolioapi.security.TrustedDeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_AUTH)
public class AuthController {

    /** Cabecera con el token de StepUpResponse para las acciones sensibles (anadir o eliminar passkeys). */
    public static final String STEP_UP_HEADER = "X-Step-Up";

    private final AuthService authService;
    private final PasskeyService passkeyService;
    private final StepUpService stepUpService;
    private final TrustedDeviceService trustedDeviceService;

    @Operation(summary = "Iniciar sesion",
            description = "Con usuario y contrasena correctos: si no hay passkeys registradas devuelve el token (`AUTHENTICATED`); "
                    + "si las hay, devuelve `PASSKEY_REQUIRED` y un reto para POST /api/auth/login/passkey. "
                    + "Tras varios intentos fallidos desde la misma IP, se bloquea durante un tiempo (429).")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiResponse(responseCode = "401", description = "Usuario o contrasena incorrectos")
    @ApiResponse(responseCode = "429", description = "Demasiados intentos fallidos; la cabecera Retry-After indica los segundos de espera")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return authService.login(request, httpRequest.getRemoteAddr());
    }

    @Operation(summary = "Iniciar sesion: segundo paso con passkey",
            description = "Recibe el reto firmado con la passkey (Face ID, Touch ID...) y devuelve el token de acceso.")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiResponse(responseCode = "401", description = "Passkey no valida, o reto caducado o ya usado")
    @ApiResponse(responseCode = "429", description = "Demasiados intentos fallidos")
    @PostMapping("/login/passkey")
    public LoginResponse loginWithPasskey(@Valid @RequestBody PasskeyLoginRequest request, HttpServletRequest httpRequest) {
        return authService.loginWithPasskey(request, httpRequest.getRemoteAddr());
    }

    @Operation(summary = "Entrar desde un dispositivo de confianza: reto",
            description = "Sin clave: para un navegador recordado en un login anterior (campo `device` de POST /api/auth/login/passkey). "
                    + "Devuelve `PASSKEY_REQUIRED` con un reto que hay que firmar con la clave del dispositivo y con una passkey. "
                    + "Si el dispositivo ya no es de confianza responde 401 con `code` UNTRUSTED_DEVICE.")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiResponse(responseCode = "401", description = "Dispositivo no recordado, caducado o funcion desactivada (code UNTRUSTED_DEVICE)")
    @ApiResponse(responseCode = "429", description = "Demasiados intentos fallidos")
    @PostMapping("/login/device/options")
    public LoginResponse deviceLoginOptions(@Valid @RequestBody DeviceLoginOptionsRequest request, HttpServletRequest httpRequest) {
        return authService.startDeviceLogin(request.deviceId(), httpRequest.getRemoteAddr());
    }

    @Operation(summary = "Entrar desde un dispositivo de confianza: firmas",
            description = "Recibe la firma del dispositivo y la de la passkey sobre el mismo reto, y devuelve el token de acceso.")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiResponse(responseCode = "401", description = "Firma no valida, reto caducado o ya usado, o dispositivo ya no de confianza (code UNTRUSTED_DEVICE)")
    @ApiResponse(responseCode = "429", description = "Demasiados intentos fallidos")
    @PostMapping("/login/device")
    public LoginResponse loginWithDevice(@Valid @RequestBody DeviceLoginRequest request, HttpServletRequest httpRequest) {
        return authService.loginWithDevice(request, httpRequest.getRemoteAddr());
    }

    @Operation(summary = "Dispositivos de confianza", description = "Navegadores en los que basta la passkey para entrar, hasta que caducan.")
    @GetMapping("/devices")
    public List<TrustedDeviceResponse> listDevices() {
        return trustedDeviceService.list();
    }

    @Operation(summary = "Olvidar un dispositivo de confianza", description = "Desde ese navegador se vuelve a pedir la clave.")
    @ApiErrors.NotFound
    @DeleteMapping("/devices/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDevice(@PathVariable Long id) {
        trustedDeviceService.delete(id);
    }

    @Operation(summary = "Passkeys registradas", description = "Si hay alguna, el login la pide como segundo factor.")
    @GetMapping("/passkeys")
    public List<PasskeyResponse> listPasskeys() {
        return passkeyService.list();
    }

    @Operation(summary = "Confirmar una accion sensible: reto",
            description = "Anadir o eliminar passkeys exige confirmar en ese momento con una passkey registrada. "
                    + "Devuelve el reto a firmar (`PASSKEY_REQUIRED`) o, si aun no hay passkeys, el token directamente (`GRANTED`).")
    @PostMapping("/step-up/options")
    public StepUpResponse stepUpOptions(@AuthenticationPrincipal Jwt jwt) {
        return stepUpService.start(jwt.getSubject());
    }

    @Operation(summary = "Confirmar una accion sensible: firma",
            description = "Recibe el reto firmado con la passkey y devuelve un token de un solo uso para la cabecera X-Step-Up.")
    @ApiErrors.BadRequest
    @ApiResponse(responseCode = "403", description = "Passkey no valida, o reto caducado o ya usado")
    @PostMapping("/step-up")
    public StepUpResponse stepUp(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasskeyLoginRequest request) {
        return stepUpService.finish(jwt.getSubject(), request);
    }

    @Operation(summary = "Opciones para registrar una passkey",
            description = "Primer paso del alta: el frontend crea la passkey con `navigator.credentials.create` y estas opciones. "
                    + "Si ya hay passkeys, exige la cabecera X-Step-Up (ver POST /api/auth/step-up).")
    @ApiResponse(responseCode = "403", description = "Falta confirmar con una passkey, o la confirmacion caduco o ya se uso")
    @PostMapping("/passkeys/registration-options")
    public PasskeyOptions.RegistrationChallenge passkeyRegistrationOptions(
            @AuthenticationPrincipal Jwt jwt, @RequestHeader(name = STEP_UP_HEADER, required = false) String stepUpToken) {
        stepUpService.require(jwt.getSubject(), stepUpToken);
        return passkeyService.startRegistration(jwt.getSubject());
    }

    @Operation(summary = "Registrar una passkey", description = "Segundo paso del alta: guarda la passkey creada en el dispositivo.")
    @ApiErrors.BadRequest
    @PostMapping("/passkeys")
    @ResponseStatus(HttpStatus.CREATED)
    public PasskeyResponse registerPasskey(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasskeyRegistrationRequest request) {
        return passkeyService.register(jwt.getSubject(), request);
    }

    @Operation(summary = "Eliminar una passkey",
            description = "Exige la cabecera X-Step-Up (ver POST /api/auth/step-up). Si se eliminan todas, el login vuelve a pedir solo la contrasena.")
    @ApiErrors.NotFound
    @ApiResponse(responseCode = "403", description = "Falta confirmar con una passkey, o la confirmacion caduco o ya se uso")
    @DeleteMapping("/passkeys/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePasskey(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                              @RequestHeader(name = STEP_UP_HEADER, required = false) String stepUpToken) {
        stepUpService.require(jwt.getSubject(), stepUpToken);
        passkeyService.delete(id);
    }
}
