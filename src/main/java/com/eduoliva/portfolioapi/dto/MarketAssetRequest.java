package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Valor de Yahoo Finance que dar de alta")
public record MarketAssetRequest(
        @Schema(description = "Simbolo en Yahoo Finance", example = "AAPL") @NotBlank @Size(max = 20) String symbol) {
}
