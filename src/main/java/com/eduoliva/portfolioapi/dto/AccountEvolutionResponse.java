package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Saldo de una cuenta en los ultimos meses, sus intereses y la prevision de los proximos")
public record AccountEvolutionResponse(
        Long accountId,
        @Schema(description = "Moneda de la cuenta", example = "EUR") String currency,
        @Schema(description = "Interes nominal anual (TIN) en %, si la cuenta genera intereses", example = "2.50") BigDecimal annualInterestRate,
        @Schema(description = "Lo que entra (o sale, en negativo) en un mes habitual sin contar intereses ni recurrentes: la mediana "
                + "de los ultimos 6 meses completos; 0 si aun no hay 3. En deudas, lo que sube (o baja) lo pendiente", example = "50.00") BigDecimal monthlyContribution,
        @Schema(description = "Meses completos con los que se ha calculado monthlyContribution (0 si hay menos de 3 y no se estima)", example = "6")
        int contributionMonths,
        @Schema(description = "Efecto en el saldo de los movimientos recurrentes y traspasos fijos previstos en los meses de la prevision",
                example = "2400.00") BigDecimal forecastRecurring,
        @Schema(description = "Intereses cobrados en los meses del historico", example = "24.60") BigDecimal interestReceived,
        @Schema(description = "Intereses previstos en los meses de la prevision", example = "31.20") BigDecimal forecastInterest,
        @Schema(description = "Saldo a fin de cada mes, del mas antiguo al mas reciente; el ultimo punto es hoy. "
                + "Empieza en el primer mes con datos") List<Point> history,
        @Schema(description = "Prevision a fin de este mes y de los siguientes") List<ForecastPoint> forecast
) {

    @Schema(description = "Saldo real en una fecha")
    public record Point(
            LocalDate date,
            @Schema(description = "Saldo (en deudas, lo pendiente)", example = "5200.00") BigDecimal balance,
            @Schema(description = "Intereses cobrados ese mes", example = "8.40") BigDecimal interest,
            @Schema(description = "Lo que movieron ese mes los recurrentes y traspasos fijos", example = "200.00") BigDecimal recurring
    ) {
    }

    @Schema(description = "Saldo previsto a fin de un mes")
    public record ForecastPoint(
            LocalDate date,
            @Schema(description = "Saldo previsto con los intereses", example = "5420.00") BigDecimal balance,
            @Schema(description = "Intereses previstos ese mes", example = "10.90") BigDecimal interest,
            @Schema(description = "Efecto en el saldo de los recurrentes y traspasos fijos previstos ese mes", example = "200.00") BigDecimal recurring,
            @Schema(description = "Resto de movimientos previstos ese mes (lo de un mes normal; en el mes actual, solo los dias que quedan)",
                    example = "50.00") BigDecimal other,
            @Schema(description = "Saldo previsto si no diera intereses", example = "5400.00") BigDecimal withoutInterest
    ) {
    }
}
