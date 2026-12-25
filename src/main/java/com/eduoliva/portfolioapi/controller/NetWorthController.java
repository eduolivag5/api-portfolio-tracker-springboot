package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.NetWorthEvolutionResponse;
import com.eduoliva.portfolioapi.dto.NetWorthResponse;
import com.eduoliva.portfolioapi.service.NetWorthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/net-worth")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_NET_WORTH)
public class NetWorthController {

    private final NetWorthService netWorthService;

    @Operation(summary = "Patrimonio total",
            description = """
                    Suma cuentas activas, inversiones y criptomonedas, y resta las deudas. Todo en la moneda base, \
                    con los ultimos precios y tipos de cambio registrados.

                    En las cuentas `BROKER` e `INVESTMENT`, guarda como saldo solo el efectivo si registras sus acciones o \
                    fondos en Inversiones: si no, se contarian dos veces.""")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping
    public NetWorthResponse current() {
        return netWorthService.current();
    }

    @Operation(summary = "Evolucion y prevision del patrimonio",
            description = """
                    Patrimonio a fin de cada uno de los ultimos meses (el ultimo punto es hoy y coincide con el patrimonio total) \
                    y prevision para los siguientes.
                    El historico toma el ultimo saldo registrado de cada cuenta hasta cada fecha (registralos en \
                    `POST /api/accounts/{id}/balance`, tambien con fechas pasadas) y las inversiones y criptomonedas que \
                    habia en cartera, valoradas al precio actual. Empieza en el primer mes con datos.
                    La prevision parte del patrimonio de hoy y suma cada mes la pendiente de la tendencia del historico \
                    (con 3 meses o mas de datos) o, si hay menos, el ahorro medio mensual de los ultimos 6 meses con \
                    movimientos. Incluye un intervalo del 80% que se ensancha con el horizonte.""")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping("/evolution")
    public NetWorthEvolutionResponse evolution(
            @Parameter(description = "Meses de historico, incluido el actual (2-120)")
            @RequestParam(defaultValue = "12") @Min(2) @Max(120) int months,
            @Parameter(description = "Meses de prevision (0-60)")
            @RequestParam(defaultValue = "12") @Min(0) @Max(60) int forecastMonths) {
        return netWorthService.evolution(months, forecastMonths);
    }
}
