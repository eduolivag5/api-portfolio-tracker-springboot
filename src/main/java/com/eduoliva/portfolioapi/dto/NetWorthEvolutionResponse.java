package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Evolucion del patrimonio en los ultimos meses y prevision de los proximos")
public record NetWorthEvolutionResponse(
        @Schema(description = "Moneda base", example = "EUR") String currency,
        @Schema(description = "Patrimonio a fin de cada mes, del mas antiguo al mas reciente. El ultimo punto es hoy. "
                + "Empieza en el primer mes con datos") List<Point> history,
        @Schema(description = "Prevision a fin de cada mes siguiente. Vacia si no hay datos para estimarla") List<ForecastPoint> forecast,
        @Schema(description = """
                Como se ha estimado la prevision: `ACCOUNTS` (suma de la prevision de cada cuenta: recurrentes, lo habitual \
                de sus otros movimientos e intereses) o `NONE` (sin datos)""",
                example = "ACCOUNTS") String method,
        @Schema(description = "Lo que cambian de media al mes las cuentas en la prevision, sin lo planificado. `null` si no hay prevision", example = "450.00")
        BigDecimal monthlyChange
) {

    @Schema(description = "Patrimonio en una fecha")
    public record Point(
            LocalDate date,
            @Schema(description = "Saldo de las cuentas, sin deudas", example = "15000.00") BigDecimal accounts,
            @Schema(description = "Inversiones (valoradas al precio actual)", example = "8000.00") BigDecimal investments,
            @Schema(description = "Criptomonedas (valoradas al precio actual)", example = "3000.00") BigDecimal crypto,
            @Schema(description = "Deudas, en positivo", example = "6000.00") BigDecimal debts,
            @Schema(description = "Cuentas + inversiones + cripto - deudas", example = "20000.00") BigDecimal netWorth
    ) {
    }

    @Schema(description = "Patrimonio previsto en una fecha, con un intervalo del 80%")
    public record ForecastPoint(
            LocalDate date,
            @Schema(description = "Valor previsto", example = "21500.00") BigDecimal netWorth,
            @Schema(description = "Limite inferior del intervalo", example = "20800.00") BigDecimal low,
            @Schema(description = "Limite superior del intervalo", example = "22200.00") BigDecimal high,
            @Schema(description = "Ingresos menos gastos planificados acumulados hasta esa fecha, ya sumados al valor previsto (negativo si se planifica gastar mas de lo que entra)", example = "-1200.00") BigDecimal planned
    ) {
    }
}
