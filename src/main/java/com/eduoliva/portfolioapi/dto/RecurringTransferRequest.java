package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.Frequency;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Datos para crear o actualizar un traspaso fijo entre cuentas propias")
public record RecurringTransferRequest(
        @Schema(description = "Id de la cuenta de origen", example = "1")
        @NotNull Long fromAccountId,

        @Schema(description = "Id de la cuenta de destino", example = "2")
        @NotNull Long toAccountId,

        @Schema(description = "Importe que sale en cada repeticion, en la moneda de la cuenta de origen", example = "300.00")
        @NotNull @Positive BigDecimal amount,

        @Schema(description = "Descripcion; se copia a los traspasos generados", example = "Ahorro mensual")
        @Size(max = 255) String description,

        @Schema(description = "Periodicidad (ver los recurrentes)", example = "MONTHLY")
        @NotNull Frequency frequency,

        @Schema(description = "Fecha del primer traspaso; fija el dia de los siguientes. Puede ser pasada", example = "2026-01-01")
        @NotNull LocalDate startDate,

        @Schema(description = "Ultimo dia en que puede repetirse. Si se omite, indefinido", example = "2027-12-31")
        LocalDate endDate,

        @Schema(description = "`false` para ponerlo en pausa. Por defecto `true`", example = "true")
        Boolean active,

        @Schema(description = "Notas libres")
        @Size(max = 500) String notes,

        @Schema(description = """
                Solo al crear: id de un traspaso ya apuntado que es la primera repeticion. Queda vinculado y no se \
                vuelve a generar en su fecha""", example = "15")
        Long fromTransferId
) {
}
