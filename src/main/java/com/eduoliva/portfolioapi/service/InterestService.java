package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.AccountBalanceSnapshotRepository;
import com.eduoliva.portfolioapi.repository.AccountRepository;
import com.eduoliva.portfolioapi.repository.CategoryRepository;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Apunta solos los intereses de las cuentas con interes anual (TIN): un ingreso el ultimo dia de cada mes.
 * Interes compuesto salvo en los depositos: saldo a fin de mes (con los intereses de meses anteriores) x TIN / 12.
 * En los depositos, interes simple: solo el capital (sin los intereses ya cobrados) x TIN / 12. Se ejecuta cada noche: el dia 1 apunta el mes que acaba de terminar y, si la
 * aplicacion estuvo parada, tambien los meses que falten desde el ultimo apuntado.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class InterestService {

    private static final Locale ES = Locale.forLanguageTag("es-ES");

    /**
     * Retencion de Hacienda sobre los intereses (rendimientos del capital mobiliario): la que aplica el banco al pagarlos.
     * En la renta, la parte del ahorro que pasa de 6.000 € al año tributa algo mas (21 % y siguientes tramos).
     */
    public static final double SAVINGS_WITHHOLDING = 0.19;
    private static final BigDecimal TWELVE_HUNDRED = BigDecimal.valueOf(1200);

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final AccountBalanceService balanceService;
    private final AccountBalanceSnapshotRepository snapshotRepository;

    /** Apunta los intereses de los meses terminados hasta hoy que aun no lo esten. */
    public List<Transaction> postDue() {
        return postDue(LocalDate.now());
    }

    public List<Transaction> postDue(LocalDate today) {
        YearMonth lastClosed = YearMonth.from(today).minusMonths(1);
        Category category = interestCategory();
        List<Transaction> posted = new ArrayList<>();
        for (Account account : accountRepository.findByActiveTrueOrderByNameAsc()) {
            if (!earnsInterest(account)) {
                continue;
            }
            // La primera vez solo el ultimo mes terminado: no se inventan intereses de meses antiguos
            YearMonth month = account.getLastInterestMonth() != null
                    ? YearMonth.from(account.getLastInterestMonth()).plusMonths(1)
                    : lastClosed;
            for (; !month.isAfter(lastClosed); month = month.plusMonths(1)) {
                Transaction transaction = post(account, month, category);
                if (transaction != null) {
                    posted.add(transaction);
                    balanceService.recalculate(account);
                }
                account.setLastInterestMonth(month.atDay(1));
            }
        }
        if (!posted.isEmpty()) {
            log.info("Intereses apuntados: {}", posted.size());
        }
        return posted;
    }

    /** Cuentas que cobran intereses: activas, tuyas (aunque sea en parte), no deudas y con TIN mayor que 0. */
    public static boolean earnsInterest(Account account) {
        return !account.getType().isLiability()
                && account.getAnnualInterestRate() != null
                && account.getAnnualInterestRate().signum() > 0
                && account.getEffectiveOwnershipPercent().signum() > 0;
    }

    private Transaction post(Account account, YearMonth month, Category category) {
        LocalDate end = month.atEndOfMonth();
        // Si aun no existia (en la realidad o en la aplicacion) no genera nada ese mes
        LocalDate opened = account.getOpeningDate() != null
                ? account.getOpeningDate()
                : account.getCreatedAt() != null ? LocalDate.ofInstant(account.getCreatedAt(), ZoneOffset.UTC) : null;
        if (opened != null && opened.isAfter(end)) {
            return null;
        }
        // Un deposito ya vencido no sigue generando
        if (account.getMaturityDate() != null && account.getMaturityDate().isBefore(month.atDay(1))) {
            return null;
        }
        if (alreadyRecorded(account, month)) {
            return null;
        }
        boolean simple = isSimpleInterest(account);
        BigDecimal balance = simple ? depositPrincipal(account, end) : balanceService.balanceAt(account, end);
        if (balance.signum() <= 0) {
            return null;
        }
        BigDecimal interest = balance.multiply(account.getAnnualInterestRate()).divide(TWELVE_HUNDRED, 10, RoundingMode.HALF_UP);
        // Abierta ese mismo mes: solo los dias que ha estado abierta
        if (account.getOpeningDate() != null && YearMonth.from(account.getOpeningDate()).equals(month)) {
            int days = end.getDayOfMonth() - account.getOpeningDate().getDayOfMonth() + 1;
            interest = interest.multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(month.lengthOfMonth()), 10, RoundingMode.HALF_UP);
        }
        interest = interest.setScale(2, RoundingMode.HALF_UP);
        if (interest.signum() <= 0) {
            return null;
        }
        Transaction transaction = new Transaction();
        transaction.setType(TransactionType.INCOME);
        transaction.setAmount(interest);
        transaction.setCurrency(account.getCurrency());
        transaction.setTransactionDate(end);
        transaction.setDescription("Intereses de " + month.getMonth().getDisplayName(TextStyle.FULL, ES));
        transaction.setCategory(category);
        transaction.setAccount(account);
        transaction.setNotes("Apuntado automáticamente: " + account.getAnnualInterestRate().stripTrailingZeros().toPlainString()
                + " % TIN sobre " + (simple ? "un capital de " : "un saldo de ") + balance.toPlainString() + " " + account.getCurrency()
                + (simple ? " (interés simple, bruto)" : " a fin de mes (interés compuesto, bruto)"));
        return transactionRepository.save(transaction);
    }

    /** Si ese mes ya hay un ingreso de intereses en la cuenta (p. ej. apuntado a mano), no se duplica. */
    /** Si un movimiento es un ingreso de intereses (apuntado solo o a mano). */
    public static boolean isInterest(Transaction t) {
        return t.getType() == TransactionType.INCOME
                && (isInterest(t.getDescription()) || (t.getCategory() != null && isInterest(t.getCategory().getName())));
    }

    private boolean alreadyRecorded(Account account, YearMonth month) {
        return transactionRepository.findByAccountIdAndTypeAndTransactionDateBetween(
                        account.getId(), TransactionType.INCOME, month.atDay(1), month.atEndOfMonth()).stream()
                .anyMatch(t -> isInterest(t.getDescription()) || (t.getCategory() != null && isInterest(t.getCategory().getName())));
    }

    /** La categoria de intereses de ingresos (ej. "Intereses y dividendos"), si la hay. */
    private Category interestCategory() {
        return categoryRepository.findByTypeOrderByNameAsc(TransactionType.INCOME).stream()
                .filter(c -> isInterest(c.getName()))
                .findFirst()
                .orElse(null);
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
