package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Resultado de convertir un importe")
public record ConversionResponse(
        @Schema(example = "100.00") BigDecimal amount,
        @Schema(example = "USD") String from,
        @Schema(example = "EUR") String to,
        LocalDate date,
        @Schema(example = "86.00") BigDecimal result
) {
}
