package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Datos para crear o renombrar un grupo de movimientos")
public record TransactionGroupRequest(
        @Schema(description = "Nombre (unico)", example = "Viaje Alemania")
        @NotBlank @Size(max = 100) String name
) {
}
