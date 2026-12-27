package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.LoginRequest;
import com.eduoliva.portfolioapi.dto.LoginResponse;
import com.eduoliva.portfolioapi.security.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_AUTH)
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Iniciar sesion",
            description = "Devuelve un JWT para enviar en la cabecera `Authorization: Bearer <token>` del resto de peticiones. "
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
}
