package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Patrimonio total en la moneda base")
public record NetWorthResponse(
        LocalDate date,
        @Schema(description = "Moneda base", example = "EUR") String currency,
        @Schema(description = "Saldo de las cuentas activas, sin contar deudas", example = "15000.00") BigDecimal accounts,
        @Schema(description = "Valor de acciones, ETF, fondos y bonos", example = "8000.00") BigDecimal investments,
        @Schema(description = "Valor de las criptomonedas", example = "3000.00") BigDecimal crypto,
        @Schema(description = "Prestamos, hipotecas y tarjetas de cuentas activas, en positivo", example = "6000.00") BigDecimal debts,
        @Schema(description = "Cuentas + inversiones + criptomonedas - deudas", example = "20000.00") BigDecimal netWorth,
        @Schema(description = "Activos en cartera que no se han sumado porque no tienen precio") List<String> assetsWithoutPrice
) {
}
