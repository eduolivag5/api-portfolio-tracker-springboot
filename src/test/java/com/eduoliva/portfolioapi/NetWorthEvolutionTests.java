package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.AccountRequest;
import com.eduoliva.portfolioapi.dto.BalanceUpdateRequest;
import com.eduoliva.portfolioapi.dto.CategoryRequest;
import com.eduoliva.portfolioapi.dto.NetWorthEvolutionResponse;
import com.eduoliva.portfolioapi.dto.PlannedMovementRequest;
import com.eduoliva.portfolioapi.dto.PlannedMovementResponse;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.dto.TransferRequest;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.PlanFrequency;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.service.AccountService;
import com.eduoliva.portfolioapi.service.CategoryService;
import com.eduoliva.portfolioapi.service.NetWorthService;
import com.eduoliva.portfolioapi.service.PlannedMovementService;
import com.eduoliva.portfolioapi.service.TransactionService;
import com.eduoliva.portfolioapi.service.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    @Autowired TransferService transfers;
    @Autowired PlannedMovementService planned;
    @Autowired CategoryService categories;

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
    void plannedMovementsCountInTheForecast() {
        Long checking = account("Corriente", AccountType.CHECKING, "900");
        balance(checking, "300", 3);
        balance(checking, "500", 2);
        balance(checking, "700", 1);
        // Del mes actual y sin hacer: sale antes del primer punto
        plan("Seguro", "100", PlanFrequency.ONCE, THIS_MONTH, null, false);
        plan("Ordenador", "300", PlanFrequency.ONCE, THIS_MONTH.plusMonths(3), null, false);
        // Pasado o ya hecho: no cuentan
        plan("Cena", "999", PlanFrequency.ONCE, THIS_MONTH.minusMonths(1), null, false);
        plan("Viaje", "999", PlanFrequency.ONCE, THIS_MONTH.plusMonths(2), null, true);
        // Mensual: el mes actual no cuenta (ya esta en el saldo de hoy), si los dos siguientes
        plan("Suministros", "50", PlanFrequency.MONTHLY, THIS_MONTH, THIS_MONTH.plusMonths(2), false);
        // Los ingresos suman, y de lo compartido solo tu parte (400 de 800)
        planned.create(new PlannedMovementRequest(TransactionType.INCOME, "Paga extra", new BigDecimal("800"), new BigDecimal("50"), null,
                PlanFrequency.ONCE, THIS_MONTH.plusMonths(2), null, null, false, null));

        NetWorthEvolutionResponse evolution = netWorth.evolution(12, 12);

        // La tendencia (+200 al mes) no cambia: lo planificado se suma aparte (gastos en negativo)
        assertThat(evolution.monthlyChange()).isEqualByComparingTo("200");
        assertThat(evolution.forecast()).extracting(NetWorthEvolutionResponse.ForecastPoint::planned)
                .usingElementComparator(BigDecimal::compareTo)
                .startsWith(new BigDecimal("-150"), new BigDecimal("200"), new BigDecimal("-100"), new BigDecimal("-100"));
        assertThat(evolution.forecast().get(0).netWorth()).isEqualByComparingTo("950");
        assertThat(evolution.forecast().get(0).low()).isEqualByComparingTo("950");
        assertThat(evolution.forecast().get(1).netWorth()).isEqualByComparingTo("1500");
        assertThat(evolution.forecast().get(2).netWorth()).isEqualByComparingTo("1400");
        assertThat(evolution.forecast().getLast().netWorth()).isEqualByComparingTo("3200");
        assertThat(evolution.forecast().getLast().planned()).isEqualByComparingTo("-100");
    }

    @Test
    void plannedMovementsAreListedByYear() {
        plan("Ordenador", "1000", PlanFrequency.ONCE, YearMonth.of(2027, 3), null, false);
        plan("Viaje a Italia", "800", PlanFrequency.ONCE, YearMonth.of(2028, 7), null, false);
        PlannedMovementResponse supplies = plan("Suministros", "200", PlanFrequency.MONTHLY, YearMonth.of(2026, 10), null, false);

        assertThat(planned.findAll(2027)).extracting(PlannedMovementResponse::name).containsExactly("Suministros", "Ordenador");
        assertThat(planned.findAll(2028)).extracting(PlannedMovementResponse::name).containsExactly("Suministros", "Viaje a Italia");
        assertThat(supplies.currency()).isEqualTo("EUR");
        assertThat(supplies.endMonth()).isNull();
        assertThat(supplies.type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(supplies.sharePercent()).isNull();
        assertThat(supplies.ownedAmount()).isEqualByComparingTo("200");
        PlannedMovementResponse shared = planned.create(new PlannedMovementRequest(TransactionType.EXPENSE, "Viaje", new BigDecimal("800"),
                new BigDecimal("50"), null, PlanFrequency.ONCE, YearMonth.of(2027, 8), null, null, false, null));
        assertThat(shared.ownedAmount()).isEqualByComparingTo("400");
        // 100 % es lo mismo que no compartido
        assertThat(planned.update(shared.id(), new PlannedMovementRequest(TransactionType.EXPENSE, "Viaje", new BigDecimal("800"),
                new BigDecimal("100"), null, PlanFrequency.ONCE, YearMonth.of(2027, 8), null, null, false, null)).sharePercent()).isNull();
        // La categoria tiene que ser del mismo tipo
        Long salary = categories.create(new CategoryRequest("Nómina extra", TransactionType.INCOME, null, null)).id();
        assertThatThrownBy(() -> planned.create(new PlannedMovementRequest(TransactionType.EXPENSE, "Mal", BigDecimal.TEN, null, null,
                PlanFrequency.ONCE, YearMonth.of(2027, 5), null, salary, false, null))).isInstanceOf(BusinessException.class);
        assertThat(planned.create(new PlannedMovementRequest(TransactionType.INCOME, "Paga", BigDecimal.TEN, null, null,
                PlanFrequency.ONCE, YearMonth.of(2027, 6), null, salary, false, null)).categoryName()).isEqualTo("Nómina extra");
        assertThatThrownBy(() -> plan("Mal", "10", PlanFrequency.MONTHLY, YearMonth.of(2027, 5), YearMonth.of(2027, 1), false))
                .isInstanceOf(BusinessException.class);
    }

    private PlannedMovementResponse plan(String name, String amount, PlanFrequency frequency, YearMonth start,
                                        YearMonth end, boolean done) {
        return planned.create(new PlannedMovementRequest(TransactionType.EXPENSE, name, new BigDecimal(amount), null, null, frequency, start, end,
                null, done, null));
    }

    @Test
    void anOneOffMonthDoesNotWidenTheWholeForecast() {
        Long id = account("Corriente", AccountType.CHECKING, "0");
        // Ahorro de 80-150 al mes, salvo un mes con una paga extra de 3000
        String[] balances = {"1000", "1100", "1180", "1330", "1450", "4450", "4540", "4650", "4770", "4870", "4990"};
        for (int i = 0; i < balances.length; i++) {
            balance(id, balances[i], balances.length - i);
        }
        accounts.updateBalance(id, new BalanceUpdateRequest(new BigDecimal("5100"), LocalDate.now(), null));

        NetWorthEvolutionResponse evolution = netWorth.evolution(12, 12);

        assertThat(evolution.method()).isEqualTo("TREND");
        NetWorthEvolutionResponse.ForecastPoint last = evolution.forecast().getLast();
        // Con la dispersion respecto a la recta el intervalo a un año era de unos 7.000; con la de cada mes, de unos 130
        assertThat(last.high().subtract(last.low())).isLessThan(new BigDecimal("1000"));
        assertThat(last.low()).isLessThan(last.netWorth());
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

    @Test
    void sharedAccountsCountOnlyTheOwnedPart() {
        account("Corriente", AccountType.CHECKING, "1000");
        var shared = accounts.create(new AccountRequest("Conjunta", AccountType.SHARED, null, null, new BigDecimal("3000"),
                null, null, null, null, null, null, null, null, new BigDecimal("40")));
        balance(shared.id(), "2000", 1);
        // Una hipoteca a medias tambien resta solo la mitad
        accounts.create(new AccountRequest("Hipoteca", AccountType.MORTGAGE, null, null, new BigDecimal("1000"),
                null, new BigDecimal("2"), null, null, null, null, new BigDecimal("100"), null, new BigDecimal("50")));

        assertThat(shared.ownershipPercent()).isEqualByComparingTo("40");
        assertThat(shared.ownedBalance()).isEqualByComparingTo("1200");
        assertThat(netWorth.current().accounts()).isEqualByComparingTo("2200");
        assertThat(netWorth.current().debts()).isEqualByComparingTo("500");
        assertThat(netWorth.current().netWorth()).isEqualByComparingTo("1700");
        assertThat(accounts.totalBalance()).isEqualByComparingTo("1700");

        // El historico tambien cuenta solo tu parte: hace un mes la conjunta tenia 2000, de los que 800 eran tuyos
        // (mas la corriente, que sin movimientos ya tenia sus 1000)
        NetWorthEvolutionResponse evolution = netWorth.evolution(12, 0);
        assertThat(evolution.history().getFirst().accounts()).isEqualByComparingTo("1800");
    }

    @Test
    void aBalanceSetLaterIsWalkedBackWithTheOlderMovements() {
        // Saldo fijado hoy y luego se meten los movimientos del mes pasado: el patrimonio de entonces se reconstruye.
        // La cuenta se abre a 0 para que el saldo de 1000 se fije despues de los movimientos (si no, el dia 1 el
        // recibo seria posterior al saldo de apertura de hoy)
        Long checking = account("Corriente", AccountType.CHECKING, "0");
        transactions.create(new TransactionRequest(TransactionType.INCOME, new BigDecimal("300"), null,
                THIS_MONTH.minusMonths(1).atDay(10), "Nómina", null, checking, null, null, null, null));
        transactions.create(new TransactionRequest(TransactionType.EXPENSE, new BigDecimal("100"), null,
                THIS_MONTH.minusMonths(1).atDay(12), "Compra", null, checking, null, null, null, null));
        // Este mes, despues del ultimo mes cerrado: a fin del mes pasado aun no habia salido
        transactions.create(new TransactionRequest(TransactionType.EXPENSE, new BigDecimal("50"), null,
                THIS_MONTH.atDay(1), "Recibo", null, checking, null, null, null, null));
        accounts.updateBalance(checking, new BalanceUpdateRequest(new BigDecimal("1000"), LocalDate.now(), null));

        NetWorthEvolutionResponse evolution = netWorth.evolution(12, 0);

        // El historico empieza en el primer mes con movimientos de las cuentas
        assertThat(evolution.history()).hasSize(2);
        assertThat(evolution.history().getFirst().date()).isEqualTo(THIS_MONTH.minusMonths(1).atEndOfMonth());
        // 1000 de hoy, mas los 50 que salieron despues
        assertThat(evolution.history().getFirst().accounts()).isEqualByComparingTo("1050");
        assertThat(evolution.history().getLast().accounts()).isEqualByComparingTo("1000");
    }

    @Test
    void anotherPersonsAccountCountsNothingButFundsTheSharedOne() {
        var joint = accounts.create(new AccountRequest("Conjunta", AccountType.SHARED, null, null, new BigDecimal("1000"),
                null, null, null, null, null, null, null, null, new BigDecimal("50")));
        var andrea = accounts.create(new AccountRequest("Cuenta de Andrea", AccountType.CHECKING, null, null, new BigDecimal("0"),
                null, null, null, null, null, null, null, null, BigDecimal.ZERO));
        assertThat(andrea.ownershipPercent()).isEqualByComparingTo("0");
        assertThat(netWorth.current().accounts()).isEqualByComparingTo("500");

        // Su aportacion a la conjunta: la mitad pasa a ser tuya, y su cuenta (en negativo) no resta nada
        transfers.create(new TransferRequest(andrea.id(), joint.id(), new BigDecimal("400"), null, null, LocalDate.now(), "Aportación", null));
        assertThat(accounts.findById(andrea.id()).ownedBalance()).isEqualByComparingTo("0");
        assertThat(netWorth.current().accounts()).isEqualByComparingTo("700");
        assertThat(accounts.totalBalance()).isEqualByComparingTo("700");
    }

    @Test
    void accountsWithoutPercentageAreFullyOwned() {
        var account = accounts.create(new AccountRequest("Ahorro", AccountType.SAVINGS, null, null, new BigDecimal("500"),
                null, null, null, null, null, null, null, null, new BigDecimal("100")));

        assertThat(account.ownershipPercent()).isEqualByComparingTo("100");
        assertThat(account.ownedBalance()).isEqualByComparingTo("500");
    }

    private Long account(String name, AccountType type, String balance) {
        return accounts.create(new AccountRequest(name, type, null, null, new BigDecimal(balance), null, null, null, null,
                null, null, null, null, null)).id();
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
