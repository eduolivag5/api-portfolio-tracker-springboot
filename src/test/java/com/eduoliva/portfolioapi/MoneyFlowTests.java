package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.*;
import com.eduoliva.portfolioapi.entity.enums.*;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.service.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Traspasos, devoluciones (bizums), divisas y patrimonio. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MoneyFlowTests {

    private static final LocalDate DINNER = LocalDate.of(2026, 10, 31);
    private static final LocalDate LATER = LocalDate.of(2026, 11, 2);
    private static final LocalDate TODAY = LocalDate.now();

    @Autowired AccountService accounts;
    @Autowired CategoryService categories;
    @Autowired BudgetService budgets;
    @Autowired MonthlySummaryService summaries;
    @Autowired TransactionService transactions;
    @Autowired TransferService transfers;
    @Autowired ExchangeRateService rates;
    @Autowired NetWorthService netWorth;
    @Autowired InvestmentAssetService assets;
    @Autowired InvestmentTransactionService trades;
    @Autowired CryptoAssetService cryptoAssets;
    @Autowired CryptoTransactionService cryptoTrades;
    @Autowired EntityManager em;

    // ---------- Devoluciones ----------

    @Test
    void bizumsReduceTheExpenseInItsOwnMonthAndCategory() {
        Long category = categories.create(new CategoryRequest("Restaurantes", TransactionType.EXPENSE, null, null)).id();
        budgets.create(new BudgetRequest(category, 2026, 10, dec("100"), null));
        Long dinner = expense("80", "EUR", category);
        income("20", "EUR", dinner);
        Long third = income("40", "EUR", null);
        TransactionResponse linked = transactions.linkReimbursement(dinner, third);

        assertThat(linked.amount()).isEqualByComparingTo("80");
        assertThat(linked.reimbursedAmount()).isEqualByComparingTo("60");
        assertThat(linked.netAmount()).isEqualByComparingTo("20");
        assertThat(transactions.reimbursements(dinner)).hasSize(2);

        MonthlySummaryResponse october = summaries.recalculate(2026, 10);
        MonthlySummaryResponse november = summaries.recalculate(2026, 11);
        assertThat(october.totalExpenses()).isEqualByComparingTo("20");
        assertThat(november.totalIncome()).isEqualByComparingTo("0");
        assertThat(november.totalExpenses()).isEqualByComparingTo("0");
        assertThat(budgets.status(2026, 10).getFirst().spent()).isEqualByComparingTo("20");
        assertThat(transactions.totalsByCategory(TransactionType.EXPENSE, DINNER, DINNER).getFirst().total())
                .isEqualByComparingTo("20");
        assertThat(transactions.search(null, null, null, null, null, PaymentMethod.BIZUM)).hasSize(2)
                .allMatch(t -> t.netAmount().signum() == 0);

        transactions.unlinkReimbursement(dinner, third);
        assertThat(summaries.recalculate(2026, 11).totalIncome()).isEqualByComparingTo("40");
        assertThat(transactions.findById(dinner).netAmount()).isEqualByComparingTo("60");
    }

    @Test
    void rejectsInvalidReimbursements() {
        Long dinner = expense("80", "EUR", null);
        income("60", "EUR", dinner);
        assertThatThrownBy(() -> income("30", "USD", dinner)).isInstanceOf(BusinessException.class);
        Long other = expense("5", "EUR", null);
        assertThatThrownBy(() -> transactions.linkReimbursement(dinner, other)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> transactions.linkReimbursement(dinner, dinner)).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsReimbursingMoreThanTheExpense() {
        Long dinner = expense("80", "EUR", null);
        income("60", "EUR", dinner);
        assertThatThrownBy(() -> income("30", "EUR", dinner)).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsLoweringExpenseBelowReimbursed() {
        Long dinner = expense("80", "EUR", null);
        income("60", "EUR", dinner);
        assertThatThrownBy(() -> transactions.update(dinner, request(TransactionType.EXPENSE, "50", "EUR", DINNER, null, null)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void deletingExpenseTurnsReimbursementsIntoIncome() {
        Long dinner = expense("80", "EUR", null);
        Long bizum = income("20", "EUR", dinner);
        em.flush();
        em.clear();
        transactions.delete(dinner);
        em.flush();
        em.clear();
        assertThat(transactions.findById(bizum).netAmount()).isEqualByComparingTo("20");
    }

    // ---------- Traspasos ----------

    @Test
    void transfersAreNeitherIncomeNorExpense() {
        Long from = account("Corriente", AccountType.CHECKING, "EUR", "1000");
        Long to = account("Ahorro", AccountType.SAVINGS, "EUR", "0");
        TransferResponse t = transfers.create(new TransferRequest(from, to, dec("300"), null, null, DINNER, null, null));

        assertThat(t.method()).isEqualTo(PaymentMethod.TRANSFER);
        assertThat(t.receivedAmount()).isEqualByComparingTo("300");
        assertThat(transfers.search(DINNER, DINNER, to)).hasSize(1);
        assertThat(transfers.search(LATER, null, null)).isEmpty();
        MonthlySummaryResponse october = summaries.recalculate(2026, 10);
        assertThat(october.totalIncome()).isEqualByComparingTo("0");
        assertThat(october.totalExpenses()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> transfers.create(new TransferRequest(from, from, dec("1"), null, null, DINNER, null, null)))
                .isInstanceOf(BusinessException.class);

        em.flush();
        em.clear();
        accounts.delete(to);
        em.flush();
        em.clear();
        assertThat(transfers.findById(t.id()).toAccountId()).isNull();
    }

    @Test
    void transferBetweenCurrenciesUsesTheRateOfTheDay() {
        rates.save("USD", dec("0.80"), DINNER);
        rates.save("USD", dec("0.90"), LATER);
        Long from = account("Euros", AccountType.CHECKING, "EUR", "1000");
        Long to = account("Dolares", AccountType.CHECKING, "USD", "0");
        assertThat(transfers.create(new TransferRequest(from, to, dec("80"), null, null, DINNER, null, null)).receivedAmount())
                .isEqualByComparingTo("100");
        assertThat(transfers.create(new TransferRequest(from, to, dec("80"), dec("98"), null, DINNER, null, null)).receivedAmount())
                .isEqualByComparingTo("98");
    }

    // ---------- Divisas ----------

    @Test
    void convertsWithTheRateInForceOnEachDate() {
        rates.saveAll(List.of(new ExchangeRateRequest("USD", dec("0.80"), LocalDate.of(2026, 10, 1)),
                new ExchangeRateRequest("USD", dec("0.90"), LocalDate.of(2026, 11, 1)),
                new ExchangeRateRequest("GBP", dec("1.20"), LocalDate.of(2026, 10, 1))));
        rates.save("USD", dec("0.95"), LocalDate.of(2026, 11, 1));

        assertThat(rates.latest()).hasSize(2);
        assertThat(rates.history("USD")).hasSize(2);
        assertThat(rates.convert(dec("100"), "USD", "EUR", DINNER).result()).isEqualByComparingTo("80");
        assertThat(rates.convert(dec("100"), "USD", "EUR", LATER).result()).isEqualByComparingTo("95");
        assertThat(rates.convert(dec("100"), "USD", "EUR", LocalDate.of(2020, 1, 1)).result()).isEqualByComparingTo("80");
        assertThat(rates.convert(dec("120"), "GBP", "USD", DINNER).result()).isEqualByComparingTo("180");
        assertThatThrownBy(() -> rates.convert(dec("1"), "JPY", "EUR", null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> rates.save("EUR", dec("1"), null)).isInstanceOf(BusinessException.class);

        expense("100", "USD", null);
        expense("10", "EUR", null);
        assertThat(summaries.recalculate(2026, 10).totalExpenses()).isEqualByComparingTo("90");
    }

    // ---------- Patrimonio ----------

    @Test
    void netWorthCombinesEverythingInBaseCurrency() {
        rates.save("USD", dec("0.50"), LocalDate.of(2026, 1, 1));
        account("Corriente", AccountType.CHECKING, "EUR", "1000");
        account("Dolares", AccountType.CHECKING, "USD", "200");
        account("Visa", AccountType.CREDIT_CARD, "EUR", "150");
        Long stock = assets.create(new InvestmentAssetRequest("STK", null, "S", InvestmentAssetType.STOCK, "USD", dec("40"), null)).id();
        Long unpriced = assets.create(new InvestmentAssetRequest("NOP", null, "N", InvestmentAssetType.ETF, null, null, null)).id();
        for (Long id : List.of(stock, unpriced)) {
            trades.create(new InvestmentTransactionRequest(id, InvestmentTransactionType.BUY, dec("10"), dec("30"), null,
                    null, null, DINNER, null, null));
        }
        // Compra en dolares de una cripto con precio en euros
        Long btc = cryptoAssets.create(new CryptoAssetRequest("BTC", "Bitcoin", null, dec("50000"), "EUR", null)).id();
        cryptoTrades.create(new CryptoTransactionRequest(btc, CryptoTransactionType.BUY, dec("0.01"), dec("60000"), "USD",
                dec("2"), "USD", DINNER.atStartOfDay(), null, null, null));

        assertThat(cryptoAssets.holding(btc).totalInvested()).isEqualByComparingTo("301");
        NetWorthResponse n = netWorth.current();
        assertThat(n.accounts()).isEqualByComparingTo("1100");
        assertThat(n.investments()).isEqualByComparingTo("200");
        assertThat(n.crypto()).isEqualByComparingTo("500");
        assertThat(n.debts()).isEqualByComparingTo("150");
        assertThat(n.netWorth()).isEqualByComparingTo("1650");
        assertThat(n.assetsWithoutPrice()).containsExactly("NOP");
        assertThat(accounts.totalBalance()).isEqualByComparingTo("950");
        assertThat(summaries.recalculate(TODAY.getYear(), TODAY.getMonthValue()).accountsBalance()).isEqualByComparingTo("950");
    }

    // ---------- Utilidades ----------

    private Long expense(String amount, String currency, Long category) {
        return transactions.create(request(TransactionType.EXPENSE, amount, currency, DINNER, category, null)).id();
    }

    private Long income(String amount, String currency, Long expenseId) {
        return transactions.create(request(TransactionType.INCOME, amount, currency, LATER, null, expenseId)).id();
    }

    private static TransactionRequest request(TransactionType type, String amount, String currency, LocalDate date,
                                              Long category, Long expenseId) {
        return new TransactionRequest(type, dec(amount), currency, date, "Cena", category, null,
                type == TransactionType.INCOME ? PaymentMethod.BIZUM : PaymentMethod.CARD, "Ana", expenseId, null);
    }

    private Long account(String name, AccountType type, String currency, String balance) {
        return accounts.create(new AccountRequest(name, type, null, currency, dec(balance), null, null, null, null,
                null, null, null, null, null)).id();
    }

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }
}
