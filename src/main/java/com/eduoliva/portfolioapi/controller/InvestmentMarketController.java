package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.InvestmentPriceRefreshResponse;
import com.eduoliva.portfolioapi.dto.MarketSearchResponse;
import com.eduoliva.portfolioapi.service.InvestmentPriceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api/investments")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_INVESTMENT_ASSETS)
public class InvestmentMarketController {

    private final InvestmentPriceService priceService;
    private final com.eduoliva.portfolioapi.service.InvestmentEvolutionService evolutionService;

    @Operation(summary = "Evolucion de todas las inversiones",
            description = "Valor de cada dia (cripto, acciones, ETF y fondos, cada uno con su cierre de ese dia) y todo lo aportado y retirado hasta entonces.")
    @GetMapping("/evolution")
    public com.eduoliva.portfolioapi.dto.CryptoEvolutionResponse evolution(
            @Parameter(description = "Dias hacia atras (2-366)") @RequestParam(defaultValue = "365") int days,
            @Parameter(description = "Moneda de los importes (EUR o USD)") @RequestParam(required = false) @jakarta.validation.constraints.Pattern(regexp = "EUR|USD") String currency) {
        return evolutionService.evolution(days, currency);
    }

    @Operation(summary = "Buscar acciones, ETF y fondos", description = "Busca en Yahoo Finance por nombre, ticker o ISIN.")
    @GetMapping("/search")
    public List<MarketSearchResponse> search(@Parameter(description = "Nombre, ticker o ISIN") @RequestParam @Size(min = 1, max = 60) String q) {
        return priceService.search(q);
    }

    @Operation(summary = "Actualizar precios de acciones, ETF y fondos",
            description = "Pide a Yahoo Finance el precio de los activos con simbolo. Si se consulto hace menos de 100 segundos devuelve lo mismo, salvo con `force=true`.")
    @PostMapping("/prices/refresh")
    public InvestmentPriceRefreshResponse refresh(@RequestParam(defaultValue = "false") boolean force) {
        return priceService.refresh(force);
    }
}
