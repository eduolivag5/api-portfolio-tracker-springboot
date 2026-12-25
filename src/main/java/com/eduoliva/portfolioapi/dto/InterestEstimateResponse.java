package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Estimacion de los intereses brutos (antes de impuestos) que genera una cuenta con su saldo actual")
public record InterestEstimateResponse(
        @Schema(description = "Id de la cuenta", example = "4") Long accountId,
        @Schema(description = "Saldo sobre el que se calcula", example = "10000.00") BigDecimal balance,
        @Schema(description = "TIN en %", example = "2.50") BigDecimal annualInterestRate,
        @Schema(description = "Intereses de un año", example = "250.00") BigDecimal annualInterest,
        @Schema(description = "Media mensual de intereses", example = "20.83") BigDecimal monthlyInterest,
        @Schema(description = "Intereses de cada abono. `null` si no se ha indicado `interestFrequency`", example = "62.50") BigDecimal interestPerPayment,
        @Schema(description = "Intereses de todo el plazo, sobre el capital inicial (o el saldo si no se indico). `null` sin fecha de apertura o de vencimiento", example = "250.00") BigDecimal interestAtMaturity,
        @Schema(description = "Moneda", example = "EUR") String currency
) {
}
