package com.eduoliva.portfolioapi.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Genera los movimientos recurrentes y los traspasos fijos vencidos al arrancar y cada noche. */
@Component
@RequiredArgsConstructor
public class RecurringTransactionScheduler {

    private final RecurringTransactionService recurringService;
    private final RecurringTransferService transferService;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 5 0 * * *")
    public void generateDue() {
        recurringService.generateDue();
        transferService.generateDue();
    }
}
