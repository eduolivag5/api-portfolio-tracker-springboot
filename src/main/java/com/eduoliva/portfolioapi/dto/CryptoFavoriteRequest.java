package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Marcar o quitar una criptomoneda de favoritos")
public record CryptoFavoriteRequest(
        @Schema(description = "Si esta en favoritos", example = "true") @NotNull Boolean favorite
) {
}
