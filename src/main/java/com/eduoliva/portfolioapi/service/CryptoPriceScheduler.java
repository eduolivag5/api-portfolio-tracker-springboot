package com.eduoliva.portfolioapi.service;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Actualiza los precios de las criptomonedas periodicamente, para que el patrimonio este al dia
 * aunque no se abra la pagina de cripto. Se configura con {@code app.crypto-prices.refresh-cron} ("-" lo desactiva).
 */
@Component
@RequiredArgsConstructor
class CryptoPriceScheduler {

    private static final Logger log = LoggerFactory.getLogger(CryptoPriceScheduler.class);

    private final CryptoPriceService priceService;

    @Scheduled(cron = "${app.crypto-prices.refresh-cron}")
    void refresh() {
        try {
            int updated = priceService.refresh(true).quotes().size();
            log.debug("Precios de criptomonedas actualizados: {}", updated);
        } catch (Exception e) {
            log.warn("No se pudieron actualizar los precios de las criptomonedas: {}", e.getMessage());
        }
    }
}
