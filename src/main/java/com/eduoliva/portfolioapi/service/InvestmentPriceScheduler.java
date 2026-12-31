package com.eduoliva.portfolioapi.service;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Actualiza los precios de acciones, ETF y fondos periodicamente, para que el patrimonio este al dia aunque no se
 * abra la pagina de inversiones. Se configura con {@code app.market-prices.refresh-cron} ("-" lo desactiva).
 */
@Component
@RequiredArgsConstructor
class InvestmentPriceScheduler {

    private static final Logger log = LoggerFactory.getLogger(InvestmentPriceScheduler.class);

    private final InvestmentPriceService priceService;

    @Scheduled(cron = "${app.market-prices.refresh-cron:0 0 * * * *}")
    void refresh() {
        try {
            int updated = priceService.refresh(true).quotes().size();
            log.debug("Precios de acciones y fondos actualizados: {}", updated);
        } catch (Exception e) {
            log.warn("No se pudieron actualizar los precios de acciones y fondos: {}", e.getMessage());
        }
    }
}
