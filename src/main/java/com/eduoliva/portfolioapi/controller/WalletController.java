package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.WalletTransactionRequest;
import com.eduoliva.portfolioapi.dto.WalletTransactionResponse;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.security.WalletKeyVerifier;
import com.eduoliva.portfolioapi.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/wallet")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_WALLET)
public class WalletController {

    public static final String KEY_HEADER = "X-Wallet-Key";

    private final WalletKeyVerifier keyVerifier;
    private final WalletService walletService;
    private final Validator validator;

    @Operation(summary = "Apuntar un pago con Apple Pay",
            description = """
                    Lo llama la automatizacion "Transaccion" de Atajos al pagar con una tarjeta de Cartera. No usa el login: \
                    lleva la clave de Cartera en la cabecera `X-Wallet-Key`, que solo permite esto. Crea un gasto con tarjeta \
                    de hoy, en la cuenta que tenga esa tarjeta asociada y con la categoria de la ultima vez en ese comercio. \
                    Si llega el mismo pago dos veces en 2 minutos, no lo repite.""")
    @ApiResponse(responseCode = "201", description = "Apuntado")
    @ApiResponse(responseCode = "200", description = "Ya estaba apuntado")
    @ApiResponse(responseCode = "401", description = "Clave de Cartera no valida")
    @ApiResponse(responseCode = "429", description = "Demasiadas peticiones o claves erroneas")
    @PostMapping("/transactions")
    public ResponseEntity<WalletTransactionResponse> record(@RequestHeader(value = KEY_HEADER, required = false) String key,
                                                            @RequestBody WalletTransactionRequest request) {
        // La clave va primero: sin ella no se dice nada de los datos (ni siquiera si son validos)
        keyVerifier.verify(key);
        Set<ConstraintViolation<WalletTransactionRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            ConstraintViolation<WalletTransactionRequest> first = violations.iterator().next();
            throw new BusinessException(first.getPropertyPath() + ": " + first.getMessage());
        }
        WalletTransactionResponse response = walletService.record(request);
        return ResponseEntity.status(response.duplicate() ? HttpStatus.OK : HttpStatus.CREATED).body(response);
    }
}
