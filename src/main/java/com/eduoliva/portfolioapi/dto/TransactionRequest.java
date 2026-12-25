package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Datos para crear o actualizar un movimiento (ingreso o gasto)")
public record TransactionRequest(
        @Schema(description = "Ingreso o gasto", example = "EXPENSE")
        @NotNull TransactionType type,

        @Schema(description = "Importe, siempre positivo (el signo lo da el tipo)", example = "54.90")
        @NotNull @Positive BigDecimal amount,

        @Schema(description = "Moneda (ISO 4217). Por defecto `EUR`", example = "EUR")
        @Pattern(regexp = "^[A-Z]{3}$", message = "debe ser un codigo ISO de 3 letras (ej. EUR)") String currency,

        @Schema(description = "Fecha del movimiento", example = "2026-11-28")
        @NotNull LocalDate transactionDate,

        @Schema(description = "Descripcion", example = "Compra semanal")
        @NotBlank @Size(max = 255) String description,

        @Schema(description = "Id de la categoria (opcional; debe ser del mismo tipo que el movimiento)", example = "3")
        Long categoryId,

        @Schema(description = "Id de la cuenta (opcional)", example = "1")
        Long accountId,

        @Schema(description = "Medio de pago: `CARD` (tarjeta), `CASH` (efectivo), `TRANSFER` (transferencia), `BIZUM`, `DIRECT_DEBIT` (domiciliacion) u `OTHER`", example = "BIZUM")
        PaymentMethod paymentMethod,

        @Schema(description = "Persona o comercio con quien se hace", example = "Ana")
        @Size(max = 100) String counterparty,

        @Schema(description = "Solo en ingresos: id del gasto que devuelve. El ingreso no cuenta como tal, sino que reduce ese gasto")
        Long reimbursedTransactionId,

        @Schema(description = "Notas libres", example = "Pagado con tarjeta")
        @Size(max = 500) String notes
) {
}
