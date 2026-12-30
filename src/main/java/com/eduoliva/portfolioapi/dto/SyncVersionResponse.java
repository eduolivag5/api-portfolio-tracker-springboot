package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Version de los datos: cambia con cualquier alta, cambio o borrado")
public record SyncVersionResponse(
        @Schema(description = "Huella de los datos; solo sirve para compararla con la anterior", example = "3f9a1c0b7e2d4a56")
        String version
) {
}
