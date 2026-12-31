package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.CryptoEvolutionResponse;
import com.eduoliva.portfolioapi.service.CryptoEvolutionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/crypto/evolution")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_CRYPTO_ASSETS)
public class CryptoEvolutionController {

    private final CryptoEvolutionService evolutionService;

    @Operation(summary = "Evolucion de la cartera de cripto",
            description = """
                    Un punto por dia de los ultimos `days` dias (como mucho 366): el valor de la cartera ese dia (la \
                    cantidad de cada moneda segun las operaciones hasta entonces, por su precio de cierre) y lo aportado \
                    neto hasta ese dia (compras con comisiones menos lo cobrado en ventas). Los precios historicos son \
                    los cierres diarios en USD de Binance; las monedas que no estan ahi usan su precio actual.""")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping
    public CryptoEvolutionResponse evolution(
            @Parameter(description = "Dias hacia atras, hoy incluido", example = "365")
            @RequestParam(defaultValue = "365") int days,
            @Parameter(description = "Moneda de los importes (ISO 4217). Por defecto, la moneda base", example = "EUR")
            @RequestParam(required = false) @Pattern(regexp = "^[A-Z]{3}$") String currency) {
        return evolutionService.evolution(days, currency);
    }
}
