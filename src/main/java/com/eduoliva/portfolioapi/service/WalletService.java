package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.dto.TransactionResponse;
import com.eduoliva.portfolioapi.dto.WalletTransactionRequest;
import com.eduoliva.portfolioapi.dto.WalletTransactionResponse;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.AccountRepository;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import com.eduoliva.portfolioapi.security.WalletProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Locale;
import java.util.Optional;

/**
 * Apunta los pagos con Apple Pay que envia el atajo del iPhone: un gasto con tarjeta, en la cuenta de esa tarjeta y
 * con la categoria de la ultima vez que se pago en ese comercio.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class WalletService {

    /** Un mismo pago repetido en este margen (la automatizacion que salta dos veces) no se apunta otra vez. */
    static final Duration DUPLICATE_WINDOW = Duration.ofMinutes(2);
    private static final String DEFAULT_DESCRIPTION = "Pago con Apple Pay";

    private final TransactionService transactionService;
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final WalletProperties properties;

    public WalletTransactionResponse record(WalletTransactionRequest request) {
        WalletCards.Money money = WalletCards.parseAmount(request.amount());
        String merchant = WalletCards.cleanMerchant(request.merchant());
        String description = merchant != null ? merchant : DEFAULT_DESCRIPTION;
        LocalDate today = LocalDate.now(properties.zone());
        Optional<Account> account = findAccount(request.card());

        Optional<Transaction> duplicate = findDuplicate(today, money.amount(), description);
        if (duplicate.isPresent()) {
            Transaction t = duplicate.get();
            String category = t.getCategory() != null ? t.getCategory().getName() : null;
            return new WalletTransactionResponse(t.getId(), t.getDescription(), t.getAmount(), t.getCurrency(),
                    t.getAccount() != null ? t.getAccount().getName() : null, category, true,
                    "Ya estaba apuntado: " + format(money) + " en " + t.getDescription());
        }

        Long categoryId = merchant != null ? guessCategory(merchant) : null;
        String notes = "Apple Pay" + (request.card() != null && !request.card().isBlank() ? " · " + request.card().trim() : "");
        TransactionResponse created = transactionService.create(new TransactionRequest(TransactionType.EXPENSE,
                money.amount(), money.currency(), today, description, categoryId, account.map(Account::getId).orElse(null),
                PaymentMethod.CARD, null, null, notes));

        return new WalletTransactionResponse(created.id(), created.description(), created.amount(), created.currency(),
                created.accountName(), created.categoryName(), false, message(money, created, request.card(), account.isPresent()));
    }

    /** La cuenta con esa tarjeta asociada (sin distinguir mayusculas ni tildes). */
    private Optional<Account> findAccount(String card) {
        if (card == null || card.isBlank()) {
            return Optional.empty();
        }
        String key = WalletCards.normalize(card);
        return accountRepository.findAll().stream()
                .filter(a -> a.getWalletCardName() != null && WalletCards.normalize(a.getWalletCardName()).equals(key))
                .findFirst();
    }

    private Optional<Transaction> findDuplicate(LocalDate date, BigDecimal amount, String description) {
        Instant since = Instant.now().minus(DUPLICATE_WINDOW);
        String key = WalletCards.normalize(description);
        return transactionRepository.findByTransactionDateAndTypeAndAmount(date, TransactionType.EXPENSE, amount).stream()
                .filter(t -> t.getCreatedAt() != null && t.getCreatedAt().isAfter(since))
                .filter(t -> WalletCards.normalize(t.getDescription()).equals(key))
                .findFirst();
    }

    /**
     * Categoria del ultimo gasto con la misma descripcion; si no hay, del ultimo cuya descripcion empieza por la
     * misma palabra ("Mercadona Albacete" -> la de "Mercadona").
     */
    private Long guessCategory(String merchant) {
        String key = WalletCards.normalize(merchant);
        String firstWord = key.split(" ")[0];
        Long sameStart = null;
        for (Transaction t : transactionRepository.findTop300ByTypeAndCategoryIsNotNullOrderByTransactionDateDescIdDesc(TransactionType.EXPENSE)) {
            String description = WalletCards.normalize(t.getDescription());
            if (description.equals(key)) {
                return t.getCategory().getId();
            }
            if (sameStart == null && firstWord.length() >= 3 && description.split(" ")[0].equals(firstWord)) {
                sameStart = t.getCategory().getId();
            }
        }
        return sameStart;
    }

    private static String message(WalletCards.Money money, TransactionResponse created, String card, boolean hasAccount) {
        StringBuilder text = new StringBuilder("Apuntado: ").append(format(money)).append(" en ").append(created.description());
        if (created.categoryName() != null) {
            text.append(" · ").append(created.categoryName());
        }
        if (card != null && !card.isBlank() && !hasAccount) {
            text.append(" (la tarjeta «").append(card.trim()).append("» no está asociada a ninguna cuenta)");
        }
        return text.toString();
    }

    /** "12,34 €" (con espacio normal: el formato de Java usa uno no separable que algunas notificaciones muestran mal). */
    private static String format(WalletCards.Money money) {
        DecimalFormat number = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.of("es", "ES")));
        return number.format(money.amount()) + " " + Currency.getInstance(money.currency()).getSymbol(Locale.of("es", "ES"));
    }
}
