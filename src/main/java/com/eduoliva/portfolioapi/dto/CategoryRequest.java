package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Datos para crear o actualizar una categoria")
public record CategoryRequest(
        @Schema(description = "Nombre (unico junto con el tipo)", example = "Supermercado")
        @NotBlank @Size(max = 100) String name,

        @Schema(description = "Tipo de movimientos que clasifica", example = "EXPENSE")
        @NotNull TransactionType type,

        @Schema(description = "Icono (emoji) para mostrarla en la interfaz", example = "🛒")
        @Size(max = 16) String icon,

        @Schema(description = "Descripcion", example = "Compra de comida y productos del hogar")
        @Size(max = 255) String description
) {
}
