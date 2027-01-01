package com.eduoliva.portfolioapi.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Genera los movimientos recurrentes, los traspasos fijos, los intereses de fin de mes y las inversiones recurrentes
 * vencidos al arrancar y cada noche.
 */
@Component
@RequiredArgsConstructor
public class RecurringTransactionScheduler {

    private final RecurringTransactionService recurringService;
    private final RecurringTransferService transferService;
    private final RecurringInvestmentService investmentService;
    private final InterestService interestService;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 5 0 * * *")
    public void generateDue() {
        recurringService.generateDue();
        transferService.generateDue();
        interestService.postDue();
        try {
            investmentService.generateDue();
        } catch (Exception e) {
            // Un fallo de las inversiones (p. ej. sin servicio de precios) no impide el resto
            org.slf4j.LoggerFactory.getLogger(RecurringTransactionScheduler.class)
                    .warn("No se pudieron apuntar las inversiones recurrentes: {}", e.getMessage());
        }
    }
}
