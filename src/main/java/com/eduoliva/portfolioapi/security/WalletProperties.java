package com.eduoliva.portfolioapi.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.ZoneId;

/**
 * Registro de pagos con Apple Pay desde Atajos (POST /api/wallet/transactions).
 *
 * @param keyHash      SHA-256 en hexadecimal de la clave que envia el atajo (cabecera X-Wallet-Key). Vacio: desactivado.
 *                     Se guarda solo la huella: quien lea la configuracion no puede usar la clave.
 * @param maxPerMinute peticiones como maximo por minuto (con clave buena o mala)
 * @param zone         zona horaria para la fecha del pago (el servidor puede ir en UTC: a las 00:30 en España seria otro dia)
 */
@ConfigurationProperties("app.wallet")
public record WalletProperties(String keyHash, @DefaultValue("20") int maxPerMinute, @DefaultValue("Europe/Madrid") ZoneId zone) {
}
