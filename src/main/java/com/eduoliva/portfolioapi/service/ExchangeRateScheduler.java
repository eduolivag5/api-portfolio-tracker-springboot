package com.eduoliva.portfolioapi.service;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Descarga los tipos de cambio al arrancar y cada dia ({@code app.exchange-rates.refresh-cron}; "-" lo desactiva).
 * El BCE los publica hacia las 16:00 CET de cada dia habil.
 */
@Component
@RequiredArgsConstructor
class ExchangeRateScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExchangeRateScheduler.class);

    private final ExchangeRateUpdater updater;

    @EventListener(ApplicationReadyEvent.class)
    void onStartup() {
        update();
    }

    @Scheduled(cron = "${app.exchange-rates.refresh-cron}")
    void update() {
        try {
            updater.updateAll();
        } catch (Exception e) {
            log.warn("No se pudieron actualizar los tipos de cambio: {}", e.getMessage());
        }
    }
}
