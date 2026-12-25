package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Ingresos y gastos fijos en una moneda, repartidos por mes")
public record RecurringSummaryResponse(
        @Schema(description = "Moneda", example = "EUR") String currency,
        @Schema(description = "Ingresos recurrentes al mes", example = "2400.00") BigDecimal monthlyIncome,
        @Schema(description = "Gastos recurrentes al mes, suscripciones incluidas", example = "950.00") BigDecimal monthlyExpenses,
        @Schema(description = "Ingresos - gastos recurrentes al mes", example = "1450.00") BigDecimal monthlyNet,
        @Schema(description = "Numero de suscripciones activas", example = "4") long activeSubscriptions,
        @Schema(description = "Coste de las suscripciones al mes", example = "45.50") BigDecimal monthlySubscriptions,
        @Schema(description = "Coste de las suscripciones al año", example = "546.00") BigDecimal annualSubscriptions
) {
}
