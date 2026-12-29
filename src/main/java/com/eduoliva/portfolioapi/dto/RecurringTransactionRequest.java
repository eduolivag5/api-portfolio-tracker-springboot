package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.Frequency;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Datos para crear o actualizar un ingreso o gasto recurrente")
public record RecurringTransactionRequest(
        @Schema(description = "Ingreso o gasto. Las suscripciones deben ser `EXPENSE`", example = "EXPENSE")
        @NotNull TransactionType type,

        @Schema(description = "Importe de cada repeticion, siempre positivo", example = "12.99")
        @NotNull @Positive BigDecimal amount,

        @Schema(description = "Moneda (ISO 4217). Por defecto `EUR`", example = "EUR")
        @Pattern(regexp = "^[A-Z]{3}$", message = "debe ser un codigo ISO de 3 letras (ej. EUR)") String currency,

        @Schema(description = "Descripcion; se copia a los movimientos generados", example = "Netflix")
        @NotBlank @Size(max = 255) String description,

        @Schema(description = """
                Periodicidad: `DAILY` (diaria), `WEEKLY` (semanal), `BIWEEKLY` (cada 2 semanas), `MONTHLY` (mensual), \
                `BIMONTHLY` (cada 2 meses), `QUARTERLY` (trimestral), `FOUR_MONTHLY` (cuatrimestral), \
                `SEMIANNUAL` (semestral) o `ANNUAL` (anual)""", example = "MONTHLY")
        @NotNull Frequency frequency,

        @Schema(description = "Fecha del primer cobro o pago; fija el dia de los siguientes. Puede ser pasada", example = "2026-01-15")
        @NotNull LocalDate startDate,

        @Schema(description = "Ultimo dia en que puede repetirse. Si se omite, indefinido", example = "2027-01-15")
        LocalDate endDate,

        @Schema(description = "Si es una suscripcion a un servicio. Por defecto `false`", example = "true")
        Boolean subscription,

        @Schema(description = "`false` para ponerlo en pausa. Por defecto `true`", example = "true")
        Boolean active,

        @Schema(description = "Id de la categoria (opcional; debe ser del mismo tipo)", example = "3")
        Long categoryId,

        @Schema(description = "Id de la cuenta (opcional)", example = "1")
        Long accountId,

        @Schema(description = "Notas libres", example = "Plan estandar")
        @Size(max = 500) String notes,

        @Schema(description = """
                Solo al crear: id de un movimiento ya apuntado que es la primera repeticion (ej. al marcar "se repite" \
                al crearlo). Queda vinculado y no se vuelve a generar en su fecha""", example = "42")
        Long fromTransactionId
) {
}
