package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Grupo de movimientos con sus totales")
public record TransactionGroupResponse(
        Long id,
        @Schema(example = "Viaje Alemania") String name,
        @Schema(description = "Movimientos del grupo (sin contar las devoluciones)", example = "8") long transactionCount,
        @Schema(description = "Gastado: los gastos ya descontadas sus devoluciones", example = "742.30") BigDecimal expenseTotal,
        @Schema(description = "Ingresos del grupo (sin las devoluciones, que ya restan en su gasto)", example = "0.00") BigDecimal incomeTotal,
        @Schema(description = "Ingresos menos gastos", example = "-742.30") BigDecimal netTotal,
        @Schema(description = "Fecha del primer movimiento. `null` si esta vacio") LocalDate firstDate,
        @Schema(description = "Fecha del ultimo movimiento. `null` si esta vacio") LocalDate lastDate
) {
}
