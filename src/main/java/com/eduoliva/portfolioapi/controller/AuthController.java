package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.LoginRequest;
import com.eduoliva.portfolioapi.dto.LoginResponse;
import com.eduoliva.portfolioapi.dto.PasskeyLoginRequest;
import com.eduoliva.portfolioapi.dto.PasskeyOptions;
import com.eduoliva.portfolioapi.dto.PasskeyRegistrationRequest;
import com.eduoliva.portfolioapi.dto.PasskeyResponse;
import com.eduoliva.portfolioapi.security.AuthService;
import com.eduoliva.portfolioapi.security.PasskeyService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_AUTH)
public class AuthController {

    private final AuthService authService;
    private final PasskeyService passkeyService;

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

    @Operation(summary = "Passkeys registradas", description = "Si hay alguna, el login la pide como segundo factor.")
    @GetMapping("/passkeys")
    public List<PasskeyResponse> listPasskeys() {
        return passkeyService.list();
    }

    @Operation(summary = "Opciones para registrar una passkey",
            description = "Primer paso del alta: el frontend crea la passkey con `navigator.credentials.create` y estas opciones.")
    @PostMapping("/passkeys/registration-options")
    public PasskeyOptions.RegistrationChallenge passkeyRegistrationOptions(@AuthenticationPrincipal Jwt jwt) {
        return passkeyService.startRegistration(jwt.getSubject());
    }

    @Operation(summary = "Registrar una passkey", description = "Segundo paso del alta: guarda la passkey creada en el dispositivo.")
    @ApiErrors.BadRequest
    @PostMapping("/passkeys")
    @ResponseStatus(HttpStatus.CREATED)
    public PasskeyResponse registerPasskey(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasskeyRegistrationRequest request) {
        return passkeyService.register(jwt.getSubject(), request);
    }

    @Operation(summary = "Eliminar una passkey", description = "Si se eliminan todas, el login vuelve a pedir solo la contrasena.")
    @ApiErrors.NotFound
    @DeleteMapping("/passkeys/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePasskey(@PathVariable Long id) {
        passkeyService.delete(id);
    }
}
