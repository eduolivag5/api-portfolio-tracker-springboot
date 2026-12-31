package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Movimientos que se meten en un grupo o se sacan de el")
public record TransactionGroupAssignRequest(
        @Schema(description = "Ids de los movimientos", example = "[12, 15, 16]")
        @NotEmpty @Size(max = 1000) List<@NotNull Long> transactionIds
) {
}
