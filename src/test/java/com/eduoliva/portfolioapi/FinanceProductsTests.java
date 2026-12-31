package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.*;
import com.eduoliva.portfolioapi.entity.RecurringTransaction;
import com.eduoliva.portfolioapi.entity.enums.*;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.repository.RecurringTransactionRepository;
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

/** Cuentas remuneradas, depositos, prestamos, inversiones, recurrentes y suscripciones. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class FinanceProductsTests {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired AccountService accounts;
    @Autowired MonthlySummaryService summaries;
    @Autowired InvestmentAssetService assets;
    @Autowired InvestmentTransactionService trades;
    @Autowired RecurringTransactionService recurring;
    @Autowired RecurringTransactionRepository recurringRepository;
    @Autowired TransactionService transactions;
    @Autowired EntityManager em;

    // ---------- Cuentas ----------

    @Test
    void debtsSubtractFromTotals() {
        account("Corriente", AccountType.CHECKING, "5000", null, null, null, null);
        account("Coche", AccountType.LOAN, "3000", "6", null, null, "200");
        account("Visa", AccountType.CREDIT_CARD, "150", null, null, null, null);

        assertThat(accounts.totalBalance()).isEqualByComparingTo("1850");
        assertThat(summaries.recalculate(TODAY.getYear(), TODAY.getMonthValue()).accountsBalance())
                .isEqualByComparingTo("1850");
    }

    @Test
    void estimatesInterest() {
        Long remunerated = account("Remunerada", AccountType.REMUNERATED, "10000", "2.5", null, null, null);
        assertThat(accounts.interestEstimate(remunerated).annualInterest()).isEqualByComparingTo("250");
        assertThat(accounts.interestEstimate(remunerated).monthlyInterest()).isEqualByComparingTo("20.83");

        Long deposit = account("Deposito", AccountType.DEPOSIT, "10000", "3",
                LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1), null);
        assertThat(accounts.interestEstimate(deposit).interestAtMaturity()).isEqualByComparingTo("300");
    }

    @Test
    void housingAndSharedAccounts() {
        assertThatThrownBy(() -> account("Vivienda", AccountType.HOUSING, "1", null, null, null, null))
                .isInstanceOf(BusinessException.class);

        Long housing = account("Vivienda", AccountType.HOUSING, "12000", "2", null, null, null);
        Long shared = account("Pareja", AccountType.SHARED, "800", null, null, null, null);
        em.flush();

        assertThat(accounts.interestEstimate(housing).annualInterest()).isEqualByComparingTo("240");
        assertThat(accounts.findById(shared).liability()).isFalse();
        assertThat(accounts.totalBalance()).isEqualByComparingTo("12800");
    }

    @Test
    void validatesProductData() {
        assertThatThrownBy(() -> account("A", AccountType.REMUNERATED, "1", null, null, null, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> account("B", AccountType.DEPOSIT, "1", "2", null, null, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> account("C", AccountType.LOAN, "1", "2", null, null, null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void amortizesByMaturityDate() {
        Long id = account("Hipoteca", AccountType.MORTGAGE, "100000", "3", null, TODAY.plusYears(20), null);
        AmortizationResponse table = accounts.amortization(id);

        assertThat(table.monthlyPayment()).isEqualByComparingTo("554.60");
        assertThat(table.remainingPayments()).isEqualTo(240);
        assertThat(table.schedule().getLast().remainingBalance()).isEqualByComparingTo("0");
        assertThat(table.schedule().stream().map(AmortizationResponse.Payment::principal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("100000");
    }

    @Test
    void amortizesByMonthlyPayment() {
        Long id = account("Sin intereses", AccountType.LOAN, "1000", "0", null, null, "300");
        AmortizationResponse table = accounts.amortization(id);
        assertThat(table.remainingPayments()).isEqualTo(4);
        assertThat(table.schedule().getLast().payment()).isEqualByComparingTo("100");

        Long impossible = account("Cuota baja", AccountType.LOAN, "10000", "12", null, null, "100");
        assertThatThrownBy(() -> accounts.amortization(impossible)).isInstanceOf(BusinessException.class);
    }

    // ---------- Inversiones ----------

    @Test
    void computesHoldingWithSplitSaleAndDividend() {
        Long id = asset("TEST", "150");
        trade(id, InvestmentTransactionType.BUY, "10", "200", null, "2", 1);
        trade(id, InvestmentTransactionType.SPLIT, "10", null, null, null, 2);
        trade(id, InvestmentTransactionType.SELL, "5", "120", null, "1", 3);
        trade(id, InvestmentTransactionType.DIVIDEND, null, null, "15", null, 4);

        InvestmentHoldingResponse h = assets.holding(id);
        assertThat(h.quantity()).isEqualByComparingTo("15");
        assertThat(h.costBasis()).isEqualByComparingTo("1501.50");
        assertThat(h.averageCost()).isEqualByComparingTo("100.10");
        assertThat(h.realizedProfitLoss()).isEqualByComparingTo("98.50");
        assertThat(h.netDividends()).isEqualByComparingTo("15");
        assertThat(h.unrealizedProfitLoss()).isEqualByComparingTo("748.50");
        assertThat(assets.holdings()).hasSize(1);
    }

    @Test
    void rejectsSellingMoreThanOwned() {
        Long id = asset("OVER", null);
        Long buy = trade(id, InvestmentTransactionType.BUY, "1", "10", null, null, 1);
        trade(id, InvestmentTransactionType.SELL, "1", "11", null, null, 2);
        assertThatThrownBy(() -> trade(id, InvestmentTransactionType.SELL, "1", "11", null, null, 3))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> trades.delete(buy)).isInstanceOf(BusinessException.class);
    }

    // ---------- Recurrentes y suscripciones ----------

    @Test
    void keepsDayOfMonthAcrossShortMonths() {
        LocalDate start = LocalDate.of(2026, 1, 31);
        assertThat(Frequency.MONTHLY.firstOnOrAfter(start, LocalDate.of(2026, 2, 1))).isEqualTo("2026-02-28");
        assertThat(Frequency.MONTHLY.firstOnOrAfter(start, LocalDate.of(2026, 3, 1))).isEqualTo("2026-03-31");
        assertThat(Frequency.QUARTERLY.firstOnOrAfter(start, LocalDate.of(2026, 5, 1))).isEqualTo("2026-07-31");
        assertThat(Frequency.BIWEEKLY.firstOnOrAfter(start, LocalDate.of(2026, 2, 1))).isEqualTo("2026-02-14");
        assertThat(Frequency.ANNUAL.firstOnOrAfter(LocalDate.of(2024, 2, 29), LocalDate.of(2028, 1, 1)))
                .isEqualTo("2028-02-29");
        for (Frequency f : Frequency.values()) {
            LocalDate date = start;
            for (int i = 0; i < 50; i++) {
                LocalDate next = f.firstOnOrAfter(start, date.plusDays(1));
                assertThat(next).isAfter(date);
                date = next;
            }
        }
    }

    @Test
    void catchesUpOnlyTheLastMonthAndGeneratesOnce() {
        Long id = recurringItem("Netflix", "12.99", Frequency.DAILY, TODAY.minusYears(1), null, true).id();

        // Al crearlo se apuntan las repeticiones de los ultimos 31 dias y la de hoy; las de antes, no
        List<TransactionResponse> generated = generatedBy(id);
        assertThat(generated).hasSize(32);
        assertThat(generated).extracting(TransactionResponse::transactionDate).contains(TODAY, TODAY.minusDays(31))
                .doesNotContain(TODAY.minusDays(32));
        assertThat(recurring.generateDue()).isEmpty();
        assertThat(generatedBy(id)).hasSize(32);
        assertThat(recurring.findById(id).nextDate()).isEqualTo(TODAY.plusDays(1));
    }

    @Test
    void aRecurringCreatedAfterItsDayIsRecordedOnThatDay() {
        // La nomina cobra el dia 27 y se crea el 31: la del 27 tiene que salir
        Long id = recurringItem("Nómina", "1500", Frequency.MONTHLY, TODAY.minusDays(4), null, false).id();

        assertThat(generatedBy(id)).singleElement().satisfies(t -> assertThat(t.transactionDate()).isEqualTo(TODAY.minusDays(4)));
        assertThat(recurring.findById(id).nextDate()).isEqualTo(TODAY.minusDays(4).plusMonths(1));
        assertThat(recurring.generateDue()).isEmpty();
    }

    @Test
    void aRepetitionAlreadyRecordedByHandIsLinkedInsteadOfDuplicated() {
        Long manual = transactions.create(new TransactionRequest(TransactionType.EXPENSE, dec("1500"), null,
                TODAY.minusDays(5), "nomina", null, null, null, null, null, null)).id();

        Long id = recurringItem("Nómina", "1500", Frequency.MONTHLY, TODAY.minusDays(4), null, false).id();

        assertThat(generatedBy(id)).singleElement().satisfies(t -> assertThat(t.id()).isEqualTo(manual));
    }

    @Test
    void existingRecurringsThatNeverRecordedAnythingCatchUpAtNight() {
        // Como los creados antes de este cambio: empezaron hace dias, no han apuntado nada y esperan al mes que viene
        Long id = recurringItem("Alquiler", "700", Frequency.MONTHLY, TODAY.plusDays(1), null, false).id();
        RecurringTransaction entity = recurringRepository.findById(id).orElseThrow();
        entity.setStartDate(TODAY.minusDays(4));
        entity.setNextDate(TODAY.minusDays(4).plusMonths(1));

        assertThat(recurring.generateDue()).singleElement().satisfies(t -> assertThat(t.transactionDate()).isEqualTo(TODAY.minusDays(4)));
        assertThat(recurring.generateDue()).isEmpty();
    }

    @Test
    void catchesUpMissedDaysAndStopsAtEndDate() {
        Long id = recurringItem("Diario", "1", Frequency.DAILY, TODAY.minusDays(10), TODAY.plusDays(5), false).id();
        RecurringTransaction entity = recurringRepository.findById(id).orElseThrow();
        entity.setNextDate(TODAY.minusDays(4));
        entity.setEndDate(TODAY.minusDays(2));

        assertThat(recurring.generateDue()).hasSize(3);
        assertThat(recurring.findById(id).nextDate()).isNull();
    }

    @Test
    void deletingRecurringKeepsGeneratedTransactions() {
        Long id = recurringItem("Gimnasio", "30", Frequency.MONTHLY, TODAY, null, true).id();
        Long txId = generatedBy(id).getFirst().id();
        em.flush();
        em.clear();
        recurring.delete(id);
        em.flush();
        em.clear();
        assertThat(transactions.findById(txId).recurringTransactionId()).isNull();
    }

    @Test
    void summarizesAndForecasts() {
        recurringItem("Seguro", "120", Frequency.ANNUAL, TODAY.plusDays(3), null, false);
        recurringItem("Spotify", "10", Frequency.MONTHLY, TODAY.plusDays(1), null, true);
        recurringItem("Dominio", "24", Frequency.ANNUAL, TODAY.plusDays(200), null, true);

        RecurringSummaryResponse s = recurring.summary().getFirst();
        assertThat(s.monthlyExpenses()).isEqualByComparingTo("22");
        assertThat(s.monthlySubscriptions()).isEqualByComparingTo("12");
        assertThat(s.annualSubscriptions()).isEqualByComparingTo("144");
        assertThat(s.activeSubscriptions()).isEqualTo(2);
        assertThat(recurring.upcoming(7)).extracting(UpcomingTransactionResponse::description)
                .containsExactly("Spotify", "Seguro");
        assertThat(recurring.findAll(true, null, null)).hasSize(2);
    }

    // ---------- Utilidades ----------

    private Long account(String name, AccountType type, String balance, String rate,
                         LocalDate opening, LocalDate maturity, String payment) {
        return accounts.create(new AccountRequest(name, type, null, null, dec(balance), null, dec(rate), null, null,
                opening, maturity, dec(payment), null, null)).id();
    }

    private Long asset(String symbol, String price) {
        return assets.create(new InvestmentAssetRequest(symbol, null, symbol, InvestmentAssetType.STOCK, null,
                dec(price), null)).id();
    }

    private Long trade(Long assetId, InvestmentTransactionType type, String quantity, String price, String gross,
                       String fee, int day) {
        return trades.create(new InvestmentTransactionRequest(assetId, type, dec(quantity), dec(price), dec(gross),
                dec(fee), null, LocalDate.of(2026, 1, day), null, null)).id();
    }

    private List<TransactionResponse> generatedBy(Long recurringId) {
        return transactions.search(null, null, null, null, null, null).stream()
                .filter(t -> recurringId.equals(t.recurringTransactionId()))
                .toList();
    }

    private RecurringTransactionResponse recurringItem(String description, String amount, Frequency frequency,
                                                       LocalDate start, LocalDate end, boolean subscription) {
        return recurring.create(new RecurringTransactionRequest(TransactionType.EXPENSE, dec(amount), null,
                description, frequency, start, end, subscription, null, null, null, null, null));
    }

    private static BigDecimal dec(String value) {
        return value != null ? new BigDecimal(value) : null;
    }
}
