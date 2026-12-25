package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** Total agregado por categoria (categoryId/categoryName son null para movimientos sin categoria). */
@Schema(description = "Total de importes de una categoria en un periodo")
public record CategoryTotalResponse(
        @Schema(description = "Id de la categoria. `null` para los movimientos sin categoria", example = "3") Long categoryId,
        @Schema(description = "Nombre de la categoria. `null` para los movimientos sin categoria", example = "Supermercado") String categoryName,
        @Schema(description = "Suma de importes", example = "312.45") BigDecimal total
) {
}
