package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.ExchangeRate;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Tipo de cambio de una divisa en una fecha")
public record ExchangeRateResponse(
        Long id,
        @Schema(description = "Divisa", example = "USD") String currency,
        @Schema(description = "Moneda base", example = "EUR") String baseCurrency,
        @Schema(description = "Valor de 1 unidad de la divisa en la moneda base", example = "0.86") BigDecimal rate,
        LocalDate date
) {
    public static ExchangeRateResponse from(ExchangeRate e, String baseCurrency) {
        return new ExchangeRateResponse(e.getId(), e.getCurrency(), baseCurrency, e.getRate(), e.getRateDate());
    }
}
