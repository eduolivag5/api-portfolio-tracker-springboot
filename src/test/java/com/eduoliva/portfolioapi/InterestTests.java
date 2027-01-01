package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.AccountEvolutionResponse;
import com.eduoliva.portfolioapi.dto.AccountRequest;
import com.eduoliva.portfolioapi.dto.BalanceUpdateRequest;
import com.eduoliva.portfolioapi.dto.RecurringTransactionRequest;
import com.eduoliva.portfolioapi.dto.RecurringTransferRequest;
import com.eduoliva.portfolioapi.entity.enums.Frequency;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.service.AccountService;
import com.eduoliva.portfolioapi.service.InterestService;
import com.eduoliva.portfolioapi.service.NetWorthService;
import com.eduoliva.portfolioapi.service.RecurringTransactionService;
import com.eduoliva.portfolioapi.service.RecurringTransferService;
import com.eduoliva.portfolioapi.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Intereses de fin de mes apuntados solos en las cuentas con TIN. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InterestTests {

    private static final LocalDate TODAY = LocalDate.now();
    private static final YearMonth LAST_MONTH = YearMonth.from(TODAY).minusMonths(1);

    @Autowired AccountService accounts;
    @Autowired TransactionService transactions;
    @Autowired InterestService interest;
    @Autowired NetWorthService netWorth;
    @Autowired RecurringTransactionService recurring;
    @Autowired RecurringTransferService recurringTransfers;

    @Test
    void theLastClosedMonthIsPostedOnceWithTheBalanceAtMonthEnd() {
        Long id = account("Remunerada", AccountType.REMUNERATED, "1000", "2.4", TODAY.minusYears(1));
        // Lo que entra despues de fin de mes no cuenta para los intereses de ese mes
        income(id, "500", TODAY, "Bizum");

        List<Transaction> posted = interest.postDue(TODAY);
        List<Transaction> again = interest.postDue(TODAY);

        assertThat(posted).hasSize(1);
        assertThat(posted.getFirst().getAmount()).isEqualByComparingTo("2.00");
        assertThat(posted.getFirst().getTransactionDate()).isEqualTo(LAST_MONTH.atEndOfMonth());
        assertThat(posted.getFirst().getType()).isEqualTo(TransactionType.INCOME);
        assertThat(posted.getFirst().getDescription()).startsWith("Intereses de ");
        assertThat(again).isEmpty();
    }

    @Test
    void missedMonthsAreCaughtUp() {
        Long id = account("Remunerada", AccountType.REMUNERATED, "1200", "12", TODAY.minusYears(1));
        interest.postDue(TODAY);

        List<Transaction> posted = interest.postDue(TODAY.plusMonths(2));

        assertThat(posted).extracting(Transaction::getTransactionDate).containsExactly(
                YearMonth.from(TODAY).atEndOfMonth(), YearMonth.from(TODAY).plusMonths(1).atEndOfMonth());
        // El segundo mes ya cuenta con los intereses del primero
        assertThat(posted.get(0).getAmount()).isEqualByComparingTo("12.00");
        assertThat(posted.get(1).getAmount()).isEqualByComparingTo("12.12");
        assertThat(accounts.findById(id).currentBalance()).isEqualByComparingTo("1224.12");
    }

    @Test
    void interestAlreadyRecordedByHandDebtsAndAccountsWithoutRateAreLeftAlone() {
        Long remunerated = account("Remunerada", AccountType.REMUNERATED, "1000", "2", TODAY.minusYears(1));
        income(remunerated, "1.50", LAST_MONTH.atDay(28), "Intereses cuenta");
        account("Préstamo", AccountType.LOAN, "5000", "6", TODAY.minusYears(1));
        account("Corriente", AccountType.CHECKING, "3000", null, TODAY.minusYears(1));
        account("Sin saldo", AccountType.REMUNERATED, "0", "3", TODAY.minusYears(1));

        assertThat(interest.postDue(TODAY)).isEmpty();
    }

    @Test
    void anAccountOpenedThatMonthOnlyEarnsTheDaysItWasOpen() {
        LocalDate opened = LAST_MONTH.atDay(10);
        account("Nueva", AccountType.REMUNERATED, "3100", "12", opened);
        // Abierta despues de fin de mes: nada
        account("Futura", AccountType.REMUNERATED, "3100", "12", TODAY.plusDays(1));

        List<Transaction> posted = interest.postDue(TODAY);

        int days = LAST_MONTH.lengthOfMonth() - 10 + 1;
        BigDecimal expected = new BigDecimal("31").multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(LAST_MONTH.lengthOfMonth()), 2, RoundingMode.HALF_UP);
        assertThat(posted).hasSize(1);
        assertThat(posted.getFirst().getAmount()).isEqualByComparingTo(expected);
    }

    @Test
    void theAccountChartShowsItsBalanceInterestAndAForecastWithCompoundInterest() {
        Long id = account("Remunerada", AccountType.REMUNERATED, "1300", "12", TODAY.minusYears(1));
        snapshot(id, "900", 4);
        snapshot(id, "1000", 3);
        snapshot(id, "1100", 2);
        snapshot(id, "1200", 1);
        income(id, "5", LAST_MONTH.atDay(28), "Intereses de prueba");

        AccountEvolutionResponse evolution = netWorth.accountEvolution(id, 12, 12);

        assertThat(evolution.history()).extracting(AccountEvolutionResponse.Point::balance)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("900"), new BigDecimal("1000"), new BigDecimal("1100"), new BigDecimal("1200"), new BigDecimal("1300"));
        assertThat(evolution.history().get(3).interest()).isEqualByComparingTo("5");
        assertThat(evolution.interestReceived()).isEqualByComparingTo("5");
        // Meses completos: +100, +100 y +95 sin los intereses: lo habitual es la mediana
        assertThat(evolution.monthlyContribution()).isEqualByComparingTo("100");
        assertThat(evolution.contributionMonths()).isEqualTo(3);
        assertThat(evolution.annualInterestRate()).isEqualByComparingTo("12");

        assertThat(evolution.forecast()).hasSize(13);
        assertThat(evolution.forecast().getFirst().date()).isEqualTo(YearMonth.from(TODAY).atEndOfMonth());
        assertThat(evolution.forecast().get(1).other()).isEqualByComparingTo("100");
        assertThat(evolution.history().get(3).recurring()).isEqualByComparingTo("0");
        AccountEvolutionResponse.ForecastPoint first = evolution.forecast().get(0);
        AccountEvolutionResponse.ForecastPoint second = evolution.forecast().get(1);
        // Los intereses de un mes tambien generan intereses el siguiente
        BigDecimal before = first.balance().add(new BigDecimal("100"));
        assertThat(second.interest()).isEqualByComparingTo(before.multiply(new BigDecimal("0.01")).setScale(2, RoundingMode.HALF_UP));
        assertThat(second.balance()).isEqualByComparingTo(before.add(second.interest()));
        assertThat(evolution.forecast().getLast().balance()).isGreaterThan(evolution.forecast().getLast().withoutInterest());
        assertThat(evolution.forecastInterest()).isEqualByComparingTo(evolution.forecast().stream()
                .map(AccountEvolutionResponse.ForecastPoint::interest).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void anAccountWithoutInterestForecastsOnlyWhatUsuallyComesIn() {
        Long id = account("Corriente", AccountType.CHECKING, "500", null, TODAY.minusYears(1));

        AccountEvolutionResponse evolution = netWorth.accountEvolution(id, 12, 12);

        assertThat(evolution.history()).hasSize(1);
        assertThat(evolution.annualInterestRate()).isNull();
        assertThat(evolution.forecast()).allSatisfy(p -> {
            assertThat(p.interest()).isEqualByComparingTo("0");
            assertThat(p.balance()).isEqualByComparingTo("500");
        });
    }

    @Test
    void depositsEarnSimpleInterestWhileOtherAccountsCompound() {
        Long deposit = accounts.create(new AccountRequest("Depósito", AccountType.DEPOSIT, null, null, new BigDecimal("1200"), null,
                new BigDecimal("12"), null, null, TODAY.minusYears(1), TODAY.plusYears(2), null, null, null)).id();
        Long remunerated = account("Remunerada", AccountType.REMUNERATED, "1200", "12", TODAY.minusYears(1));

        interest.postDue(TODAY);
        List<Transaction> posted = interest.postDue(TODAY.plusMonths(2));

        // Sin capital inicial indicado, el del deposito es su saldo menos los intereses ya cobrados: siempre 1200
        assertThat(posted).filteredOn(t -> t.getAccount().getId().equals(deposit)).extracting(Transaction::getAmount)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("12.00"), new BigDecimal("12.00"));
        assertThat(posted).filteredOn(t -> t.getAccount().getId().equals(remunerated)).extracting(Transaction::getAmount)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("12.00"), new BigDecimal("12.12"));
        assertThat(posted.getFirst().getNotes()).contains("interés");

        AccountEvolutionResponse evolution = netWorth.accountEvolution(deposit, 12, 12);
        assertThat(evolution.forecast()).allSatisfy(p -> assertThat(p.interest()).isEqualByComparingTo("12.00"));
    }

    @Test
    void theForecastAddsTheScheduledRecurringMovementsAndTransfersOfTheAccount() {
        Long id = account("Corriente", AccountType.CHECKING, "1000", null, TODAY.minusYears(1));
        Long other = account("Ahorro", AccountType.SAVINGS, "0", null, TODAY.minusYears(1));
        LocalDate nextMonth = YearMonth.from(TODAY).plusMonths(1).atDay(1);
        recurring.create(new RecurringTransactionRequest(TransactionType.INCOME, new BigDecimal("200"), null, "Nómina",
                Frequency.MONTHLY, nextMonth, null, null, null, null, id, null, null));
        // Seis meses de traspaso de 50 a la otra cuenta
        recurringTransfers.create(new RecurringTransferRequest(id, other, new BigDecimal("50"), "Ahorro", Frequency.MONTHLY,
                nextMonth, nextMonth.plusMonths(5), null, null, null));

        AccountEvolutionResponse evolution = netWorth.accountEvolution(id, 12, 12);
        AccountEvolutionResponse savings = netWorth.accountEvolution(other, 12, 12);

        assertThat(evolution.forecast().getFirst().recurring()).isEqualByComparingTo("0");
        assertThat(evolution.forecast().get(1).recurring()).isEqualByComparingTo("150");
        assertThat(evolution.forecast().get(7).recurring()).isEqualByComparingTo("200");
        assertThat(evolution.forecastRecurring()).isEqualByComparingTo("2100");
        assertThat(evolution.forecast().getLast().balance()).isEqualByComparingTo("3100");
        assertThat(savings.forecast().getLast().balance()).isEqualByComparingTo("300");
    }

    @Test
    void aOneOffDepositIsNotRepeatedEveryMonth() {
        // La cuenta estaba a 0 y el mes pasado entro de golpe un dinero extraordinario; despues, solo el traspaso fijo
        Long id = account("Ahorro", AccountType.SAVINGS, "1316.08", null, TODAY.minusYears(1));
        Long origin = account("Corriente", AccountType.CHECKING, "5000", null, TODAY.minusYears(1));
        snapshot(id, "0", 2);
        snapshot(id, "1316.08", 1);
        recurringTransfers.create(new RecurringTransferRequest(origin, id, new BigDecimal("400"), "Ahorro", Frequency.MONTHLY,
                YearMonth.from(TODAY).plusMonths(1).atDay(1), null, null, null, null));

        AccountEvolutionResponse evolution = netWorth.accountEvolution(id, 12, 12);

        assertThat(evolution.monthlyContribution()).isEqualByComparingTo("0");
        assertThat(evolution.contributionMonths()).isZero();
        assertThat(evolution.forecast()).allSatisfy(p -> assertThat(p.other()).isEqualByComparingTo("0"));
        assertThat(evolution.forecast().getLast().balance()).isEqualByComparingTo("6116.08");
    }

    @Test
    void netInterestDiscountsTheWithholdingAndCompoundsWhatIsLeft() {
        Long id = account("Remunerada", AccountType.REMUNERATED, "1000", "12", TODAY.minusYears(1));

        AccountEvolutionResponse gross = netWorth.accountEvolution(id, 12, 60, false);
        AccountEvolutionResponse net = netWorth.accountEvolution(id, 12, 60, true);

        assertThat(net.forecast()).hasSize(61);
        // Primer mes: 10 brutos, 8,10 netos
        assertThat(gross.forecast().getFirst().interest()).isEqualByComparingTo("10.00");
        assertThat(net.forecast().getFirst().interest()).isEqualByComparingTo("8.10");
        assertThat(net.forecast().get(1).interest()).isEqualByComparingTo("8.17");
        assertThat(net.forecastInterest()).isLessThan(gross.forecastInterest());
    }

    private void snapshot(Long accountId, String amount, int monthsAgo) {
        accounts.updateBalance(accountId, new BalanceUpdateRequest(new BigDecimal(amount),
                YearMonth.from(TODAY).minusMonths(monthsAgo).atEndOfMonth(), null));
    }

    private Long account(String name, AccountType type, String balance, String rate, LocalDate opened) {
        return accounts.create(new AccountRequest(name, type, null, null, new BigDecimal(balance), null,
                rate == null ? null : new BigDecimal(rate), null, null, opened,
                type == AccountType.LOAN ? TODAY.plusYears(3) : null, null, null, null)).id();
    }

    private void income(Long accountId, String amount, LocalDate date, String description) {
        transactions.create(new TransactionRequest(TransactionType.INCOME, new BigDecimal(amount), null, date, description,
                null, accountId, null, null, null, null));
    }
}
