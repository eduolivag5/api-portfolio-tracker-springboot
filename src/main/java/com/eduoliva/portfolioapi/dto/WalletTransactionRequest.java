package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Pago con Apple Pay tal cual lo da la automatizacion \"Transaccion\" de Atajos en el iPhone")
public record WalletTransactionRequest(
        @Schema(description = "Importe con el formato del iPhone (con o sin simbolo de moneda)", example = "12,34 €")
        @NotBlank @Size(max = 50) String amount,

        @Schema(description = "Comercio, como lo pone el datafono", example = "MERCADONA 1234 ALBACETE")
        @Size(max = 255) String merchant,

        @Schema(description = "Nombre de la tarjeta en Cartera: decide la cuenta (la que tenga esa tarjeta asociada)", example = "ING Débito")
        @Size(max = 100) String card
) {
}
