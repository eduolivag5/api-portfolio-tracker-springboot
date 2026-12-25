package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Cuadro de amortizacion de lo que queda de un prestamo (cuota constante, sistema frances)")
public record AmortizationResponse(
        @Schema(description = "Id de la cuenta", example = "5") Long accountId,
        @Schema(description = "Capital pendiente hoy", example = "8000.00") BigDecimal outstandingBalance,
        @Schema(description = "Cuota mensual (la indicada en la cuenta o la calculada segun el vencimiento)", example = "250.00") BigDecimal monthlyPayment,
        @Schema(description = "Cuotas que quedan", example = "35") int remainingPayments,
        @Schema(description = "Intereses que quedan por pagar", example = "612.30") BigDecimal totalInterest,
        @Schema(description = "Fecha de la ultima cuota. `null` si ya esta pagado") LocalDate payoffDate,
        @Schema(description = "Moneda", example = "EUR") String currency,
        List<Payment> schedule
) {
    @Schema(name = "AmortizationPayment", description = "Cuota del cuadro de amortizacion")
    public record Payment(
            int number,
            LocalDate date,
            BigDecimal payment,
            BigDecimal interest,
            BigDecimal principal,
            @Schema(description = "Capital pendiente despues de la cuota") BigDecimal remainingBalance
    ) {
    }
}
