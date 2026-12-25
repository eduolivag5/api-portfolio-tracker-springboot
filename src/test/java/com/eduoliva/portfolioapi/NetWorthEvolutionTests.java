package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.AccountRequest;
import com.eduoliva.portfolioapi.dto.BalanceUpdateRequest;
import com.eduoliva.portfolioapi.dto.NetWorthEvolutionResponse;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.service.AccountService;
import com.eduoliva.portfolioapi.service.NetWorthService;
import com.eduoliva.portfolioapi.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

/** Evolucion del patrimonio y su prevision. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class NetWorthEvolutionTests {

    private static final LocalDate TODAY = LocalDate.now();
    private static final YearMonth THIS_MONTH = YearMonth.from(TODAY);

    @Autowired AccountService accounts;
    @Autowired TransactionService transactions;
    @Autowired NetWorthService netWorth;

    @Test
    void withoutDataThereIsNoHistoryNorForecast() {
        NetWorthEvolutionResponse evolution = netWorth.evolution(12, 12);

        assertThat(evolution.history()).isEmpty();
        assertThat(evolution.forecast()).isEmpty();
        assertThat(evolution.method()).isEqualTo("NONE");
        assertThat(evolution.monthlyChange()).isNull();
    }

    @Test
    void historyStartsAtFirstMonthWithDataAndForecastFollowsTrend() {
        Long checking = account("Corriente", AccountType.CHECKING, "1000");
        balance(checking, "400", 3);
        balance(checking, "600", 2);
        balance(checking, "800", 1);
        // Las deudas restan tambien en el historico
        Long card = account("Visa", AccountType.CREDIT_CARD, "100");
        balance(card, "100", 3);

        NetWorthEvolutionResponse evolution = netWorth.evolution(12, 12);

        assertThat(evolution.history()).hasSize(4);
        assertThat(evolution.history()).extracting(NetWorthEvolutionResponse.Point::netWorth)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("300"), new BigDecimal("500"), new BigDecimal("700"), new BigDecimal("900"));
        assertThat(evolution.history().getFirst().date()).isEqualTo(THIS_MONTH.minusMonths(3).atEndOfMonth());
        assertThat(evolution.history().getLast().date()).isEqualTo(TODAY);
        assertThat(evolution.history().getLast().debts()).isEqualByComparingTo("100");

        // Crece 200 al mes en linea recta: sin dispersion, el intervalo se cierra sobre la prevision
        assertThat(evolution.method()).isEqualTo("TREND");
        assertThat(evolution.monthlyChange()).isEqualByComparingTo("200");
        assertThat(evolution.forecast()).hasSize(12);
        NetWorthEvolutionResponse.ForecastPoint first = evolution.forecast().getFirst();
        assertThat(first.date()).isEqualTo(THIS_MONTH.plusMonths(1).atEndOfMonth());
        assertThat(first.netWorth()).isEqualByComparingTo("1100");
        assertThat(first.low()).isEqualByComparingTo("1100");
        assertThat(first.high()).isEqualByComparingTo("1100");
        assertThat(evolution.forecast().getLast().netWorth()).isEqualByComparingTo("3300");
    }

    @Test
    void withLittleHistoryForecastUsesAverageSavings() {
        account("Corriente", AccountType.CHECKING, "5000");
        movement(TransactionType.INCOME, "2000", 1);
        movement(TransactionType.EXPENSE, "1400", 1);
        movement(TransactionType.INCOME, "2000", 2);
        movement(TransactionType.EXPENSE, "1600", 2);

        NetWorthEvolutionResponse evolution = netWorth.evolution(12, 6);

        assertThat(evolution.history()).hasSize(1);
        assertThat(evolution.method()).isEqualTo("SAVINGS");
        assertThat(evolution.monthlyChange()).isEqualByComparingTo("500");
        assertThat(evolution.forecast()).hasSize(6);
        assertThat(evolution.forecast().getLast().netWorth()).isEqualByComparingTo("8000");
        // Ahorro de 600 y 400: hay dispersion, asi que el intervalo se abre
        assertThat(evolution.forecast().getLast().low()).isLessThan(evolution.forecast().getLast().netWorth());
        assertThat(evolution.forecast().getLast().high()).isGreaterThan(evolution.forecast().getLast().netWorth());
    }

    private Long account(String name, AccountType type, String balance) {
        return accounts.create(new AccountRequest(name, type, null, null, new BigDecimal(balance), null, null, null, null,
                null, null, null, null)).id();
    }

    /** Saldo registrado a fin del mes de hace {@code monthsAgo} meses. */
    private void balance(Long accountId, String amount, int monthsAgo) {
        accounts.updateBalance(accountId, new BalanceUpdateRequest(new BigDecimal(amount),
                THIS_MONTH.minusMonths(monthsAgo).atEndOfMonth(), null));
    }

    private void movement(TransactionType type, String amount, int monthsAgo) {
        transactions.create(new TransactionRequest(type, new BigDecimal(amount), null,
                THIS_MONTH.minusMonths(monthsAgo).atDay(10), "Movimiento", null, null, null, null, null, null));
    }
}
