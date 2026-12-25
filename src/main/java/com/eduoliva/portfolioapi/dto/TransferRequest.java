package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Datos para crear o actualizar un traspaso entre cuentas propias")
public record TransferRequest(
        @Schema(description = "Id de la cuenta de origen", example = "1")
        @NotNull Long fromAccountId,

        @Schema(description = "Id de la cuenta de destino", example = "2")
        @NotNull Long toAccountId,

        @Schema(description = "Importe que sale, en la moneda de la cuenta de origen", example = "500.00")
        @NotNull @Positive BigDecimal amount,

        @Schema(description = "Importe que llega, en la moneda de la cuenta de destino. Solo si las monedas son distintas; si se omite, se calcula con el tipo de cambio de la fecha", example = "500.00")
        @Positive BigDecimal receivedAmount,

        @Schema(description = "Medio: `TRANSFER` (transferencia), `BIZUM`, `CASH` (p. ej. retirada en cajero)... Por defecto `TRANSFER`", example = "TRANSFER")
        PaymentMethod method,

        @Schema(description = "Fecha del traspaso", example = "2026-12-01")
        @NotNull LocalDate transferDate,

        @Schema(description = "Descripcion", example = "Ahorro mensual")
        @Size(max = 255) String description,

        @Schema(description = "Notas libres")
        @Size(max = 500) String notes
) {
}
