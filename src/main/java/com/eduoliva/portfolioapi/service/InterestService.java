package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.AccountBalanceSnapshotRepository;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Reglas de los intereses de las cuentas para la prevision (no apunta nada: los intereses cobrados se apuntan a mano).
 * Interes compuesto salvo en los depositos: saldo a fin de mes (con los intereses de meses anteriores) x TIN / 12.
 * En los depositos, interes simple: solo el capital (sin los intereses ya cobrados) x TIN / 12.
 */
@Service
@RequiredArgsConstructor
public class InterestService {

    /**
     * Retencion de Hacienda sobre los intereses (rendimientos del capital mobiliario): la que aplica el banco al pagarlos.
     * En la renta, la parte del ahorro que pasa de 6.000 € al año tributa algo mas (21 % y siguientes tramos).
     */
    public static final double SAVINGS_WITHHOLDING = 0.19;

    private final TransactionRepository transactionRepository;
    private final AccountBalanceService balanceService;
    private final AccountBalanceSnapshotRepository snapshotRepository;

    /** Cuentas que cobran intereses: activas, tuyas (aunque sea en parte), no deudas y con TIN mayor que 0. */
    public static boolean earnsInterest(Account account) {
        return !account.getType().isLiability()
                && account.getAnnualInterestRate() != null
                && account.getAnnualInterestRate().signum() > 0
                && account.getEffectiveOwnershipPercent().signum() > 0;
    }

    /** Si un movimiento es un ingreso de intereses (por su descripcion o su categoria). */
    public static boolean isInterest(Transaction t) {
        return t.getType() == TransactionType.INCOME
                && (isInterest(t.getDescription()) || (t.getCategory() != null && isInterest(t.getCategory().getName())));
    }

    /** Los depositos dan interes simple: lo cobrado no genera mas intereses. El resto de cuentas, compuesto. */
    public static boolean isSimpleInterest(Account account) {
        return account.getType() == AccountType.DEPOSIT;
    }

    /**
     * Capital de un deposito en una fecha: el inicial si se indico; si no, el saldo de ese dia menos los intereses
     * cobrados hasta entonces que ese saldo incluye: los posteriores al ultimo saldo anotado a mano (los anteriores ya
     * estaban dentro de ese saldo, que se toma como capital).
     */
    @Transactional(readOnly = true)
    public BigDecimal depositPrincipal(Account account, LocalDate date) {
        if (account.getInitialAmount() != null) {
            return account.getInitialAmount();
        }
        AccountBalanceSnapshot anchor = snapshotRepository
                .findFirstByAccountIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(account.getId(), date).orElse(null);
        BigDecimal interest = transactionRepository.findByAccountIdAndTypeAndTransactionDateBetween(
                        account.getId(), TransactionType.INCOME, LocalDate.of(1900, 1, 1), date).stream()
                .filter(InterestService::isInterest)
                .filter(t -> anchor == null || t.getTransactionDate().isAfter(anchor.getSnapshotDate())
                        || (t.getTransactionDate().equals(anchor.getSnapshotDate()) && t.getCreatedAt() != null
                            && anchor.getUpdatedAt() != null && !t.getCreatedAt().isBefore(anchor.getUpdatedAt())))
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return balanceService.balanceAt(account, date).subtract(interest);
    }

    /** Si un texto (descripcion o categoria) habla de intereses. */
    public static boolean isInterest(String text) {
        return text != null && Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).contains("interes");
    }
}
