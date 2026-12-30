package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Gasto apuntado desde Cartera")
public record WalletTransactionResponse(
        Long id,
        String description,
        BigDecimal amount,
        String currency,
        @Schema(description = "Cuenta de la tarjeta, o null si ninguna cuenta tiene esa tarjeta asociada") String accountName,
        @Schema(description = "Categoria deducida del comercio (la de la ultima vez), o null") String categoryName,
        @Schema(description = "Si ya estaba apuntado (mismo importe y comercio hace menos de 2 minutos): no se ha creado otro") boolean duplicate,
        @Schema(description = "Texto para la notificacion del iPhone", example = "Apuntado: 12,34 € en Mercadona · Supermercado")
        String message
) {
}
