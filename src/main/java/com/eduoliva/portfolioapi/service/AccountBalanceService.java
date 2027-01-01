package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.Transfer;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.AccountBalanceSnapshotRepository;
import com.eduoliva.portfolioapi.repository.AccountRepository;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import com.eduoliva.portfolioapi.repository.TransferRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Mantiene el saldo actual de las cuentas al dia con los movimientos y traspasos.
 *
 * <p>El saldo se calcula siempre desde el ultimo saldo anotado a mano (el ultimo registro del historico)
 * sumando todo lo que ha pasado despues: movimientos y traspasos de dias posteriores, o del mismo dia
 * pero creados despues de anotar el saldo. Al recalcular desde cero, crear, editar, borrar o cambiar de
 * cuenta o de fecha un movimiento siempre deja el saldo bien, sin ir acumulando diferencias.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AccountBalanceService {

    private final AccountRepository accountRepository;
    private final AccountBalanceSnapshotRepository snapshotRepository;
    private final TransactionRepository transactionRepository;
    private final TransferRepository transferRepository;
    private final ExchangeRateService exchangeRateService;

    /** Recalcula el saldo de las cuentas indicadas (se ignoran las nulas y las repetidas). */
    public void recalculate(Account... accounts) {
        Stream.of(accounts).filter(Objects::nonNull).map(Account::getId).distinct()
                .forEach(id -> accountRepository.findById(id).ifPresent(this::recalculate));
    }

    public void recalculate(Account account) {
        if (account == null) {
            return;
        }
        LocalDate today = LocalDate.now();
        AccountBalanceSnapshot anchor = snapshotRepository
                .findFirstByAccountIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(account.getId(), today)
                .orElse(null);
        if (anchor == null) {
            return; // Sin ningun saldo anotado no hay de donde partir: se deja el que tenga
        }
        BigDecimal flow = BigDecimal.ZERO; // Entradas menos salidas de dinero en la cuenta
        for (Transaction t : transactionRepository.findAfterBalance(
                account.getId(), anchor.getSnapshotDate(), anchor.getUpdatedAt())) {
            BigDecimal amount = inAccountCurrency(t.getAmount(), t.getCurrency(), account, t.getTransactionDate());
            flow = t.getType() == TransactionType.INCOME ? flow.add(amount) : flow.subtract(amount);
        }
        for (Transfer t : transferRepository.findAfterBalance(
                account.getId(), anchor.getSnapshotDate(), anchor.getUpdatedAt())) {
            if (isAccount(t.getFromAccount(), account)) {
                flow = flow.subtract(inAccountCurrency(t.getAmount(), t.getCurrency(), account, t.getTransferDate()));
            }
            if (isAccount(t.getToAccount(), account)) {
                flow = flow.add(inAccountCurrency(t.getReceivedAmount(), t.getReceivedCurrency(), account,
                        t.getTransferDate()));
            }
        }
        // En las deudas el saldo es lo que se debe: un gasto lo aumenta y un pago (entrada) lo reduce
        BigDecimal balance = anchor.getBalance().add(account.getType().signed(flow)).setScale(2, RoundingMode.HALF_UP);
        if (account.getCurrentBalance() == null || account.getCurrentBalance().compareTo(balance) != 0) {
            account.setCurrentBalance(balance);
        }
    }

    /**
     * Saldo que tenia la cuenta al terminar un dia: el actual menos lo que ha entrado y salido despues
     * (en las deudas, lo que se debia).
     */
    @Transactional(readOnly = true)
    public BigDecimal balanceAt(Account account, LocalDate date) {
        Instant never = Instant.parse("9999-12-31T00:00:00Z"); // Solo cuentan los de dias posteriores
        BigDecimal flow = BigDecimal.ZERO;
        for (Transaction t : transactionRepository.findAfterBalance(account.getId(), date, never)) {
            BigDecimal amount = inAccountCurrency(t.getAmount(), t.getCurrency(), account, t.getTransactionDate());
            flow = t.getType() == TransactionType.INCOME ? flow.add(amount) : flow.subtract(amount);
        }
        for (Transfer t : transferRepository.findAfterBalance(account.getId(), date, never)) {
            if (isAccount(t.getFromAccount(), account)) {
                flow = flow.subtract(inAccountCurrency(t.getAmount(), t.getCurrency(), account, t.getTransferDate()));
            }
            if (isAccount(t.getToAccount(), account)) {
                flow = flow.add(inAccountCurrency(t.getReceivedAmount(), t.getReceivedCurrency(), account, t.getTransferDate()));
            }
        }
        return account.getCurrentBalance().subtract(account.getType().signed(flow)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Al arrancar se ponen al dia todas las cuentas, por si hay movimientos anteriores a esta funcion. */
    @EventListener(ApplicationReadyEvent.class)
    public void recalculateAll() {
        accountRepository.findAll().forEach(this::recalculate);
        log.info("Saldos de las cuentas recalculados con los movimientos");
    }

    private static boolean isAccount(Account candidate, Account account) {
        return candidate != null && candidate.getId().equals(account.getId());
    }

    private BigDecimal inAccountCurrency(BigDecimal amount, String currency, Account account, LocalDate date) {
        if (currency == null || currency.equals(account.getCurrency())) {
            return amount;
        }
        return exchangeRateService.converter().convert(amount, currency, account.getCurrency(), date);
    }
}
