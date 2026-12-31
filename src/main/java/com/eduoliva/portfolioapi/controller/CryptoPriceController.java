package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.CryptoMarketCoinResponse;
import com.eduoliva.portfolioapi.dto.CryptoPriceRefreshResponse;
import com.eduoliva.portfolioapi.service.CryptoPriceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/crypto/prices")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_CRYPTO_ASSETS)
public class CryptoPriceController {

    private final CryptoPriceService priceService;

    @Operation(summary = "Buscar criptomonedas en el mercado",
            description = """
                    Busca por simbolo o nombre entre las 200 primeras criptomonedas por capitalizacion (CoinMarketCap), \
                    con su precio en la moneda base. Si no hay coincidencias, busca el simbolo exacto en todo el mercado.

                    Para dar de alta una, crea el criptoactivo con su `cmcId` como `externalId`: asi sus precios se actualizan solos.""")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "502", description = "El servicio de precios no responde")
    @GetMapping("/search")
    public List<CryptoMarketCoinResponse> search(
            @Parameter(description = "Simbolo o nombre (vacio: las mas grandes)", example = "bitcoin")
            @RequestParam(defaultValue = "") String query) {
        return priceService.search(query);
    }

    @Operation(summary = "Actualizar precios",
            description = """
                    Consulta el precio actual de los criptoactivos con `externalId` de CoinMarketCap y lo guarda. \
                    Tambien se hace automaticamente cada hora.

                    Si se consulto hace menos de 100 segundos devuelve el mismo resultado, salvo con `force=true`.""")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "502", description = "El servicio de precios no responde")
    @PostMapping("/refresh")
    public CryptoPriceRefreshResponse refresh(
            @Parameter(description = "Ignorar la consulta reciente y pedir precios nuevos")
            @RequestParam(defaultValue = "false") boolean force) {
        return priceService.refresh(force);
    }
}
