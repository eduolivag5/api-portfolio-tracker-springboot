package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.BudgetOverviewResponse;
import com.eduoliva.portfolioapi.dto.BudgetOverviewResponse.MonthStatus;
import com.eduoliva.portfolioapi.dto.BudgetRuleRequest;
import com.eduoliva.portfolioapi.dto.BudgetRuleResponse;
import com.eduoliva.portfolioapi.dto.CategoryRequest;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.entity.enums.BudgetRuleKind;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.service.BudgetPlanService;
import com.eduoliva.portfolioapi.service.CategoryService;
import com.eduoliva.portfolioapi.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Objetivos mensuales de ahorro y de gasto por categoria, y como se cumplen. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BudgetPlanTests {

    private static final YearMonth NOW = YearMonth.now();

    @Autowired BudgetPlanService plan;
    @Autowired TransactionService transactions;
    @Autowired CategoryService categories;
    @Autowired tools.jackson.databind.json.JsonMapper json;

    @Test
    void monthsTravelAsYearMonthText() {
        BudgetRuleResponse goal = plan.create(new BudgetRuleRequest(BudgetRuleKind.SAVINGS, null, dec("500"), null));
        assertThat(json.writeValueAsString(goal)).contains("\"startMonth\":\"" + NOW + "\"");
        assertThat(json.readValue("{\"kind\":\"SAVINGS\",\"amount\":1,\"startMonth\":\"2026-01\"}", BudgetRuleRequest.class).startMonth())
                .isEqualTo(YearMonth.of(2026, 1));
    }

    @Test
    void judgesEachClosedMonthAgainstItsSavingsGoal() {
        // Hace 3 meses ahorro 600, hace 2 ahorro 200, el pasado ahorro 900; objetivo de 500 desde hace 3 meses
        month(3, "2000", "1400");
        month(2, "2000", "1800");
        month(1, "2000", "1100");
        plan.create(new BudgetRuleRequest(BudgetRuleKind.SAVINGS, null, dec("500"), NOW.minusMonths(3)));

        BudgetOverviewResponse overview = plan.overview(12);

        assertThat(overview.months()).extracting(MonthStatus::month)
                .containsExactly(NOW.minusMonths(3), NOW.minusMonths(2), NOW.minusMonths(1), NOW);
        assertThat(overview.months()).extracting(MonthStatus::savingsMet).containsExactly(true, false, true, null);
        assertThat(overview.months().get(1).savings()).isEqualByComparingTo("200");
        assertThat(overview.monthsEvaluated()).isEqualTo(3);
        assertThat(overview.monthsMet()).isEqualTo(2);
        assertThat(overview.streak()).isEqualTo(1);
        assertThat(overview.averageSavings()).isEqualByComparingTo("566.67");
    }

    @Test
    void changingTheGoalKeepsTheOldAmountForPastMonths() {
        month(1, "2000", "1600"); // ahorro 400
        BudgetRuleResponse goal = plan.create(new BudgetRuleRequest(BudgetRuleKind.SAVINGS, null, dec("300"), NOW.minusMonths(1)));

        BudgetRuleResponse changed = plan.updateAmount(goal.id(), dec("800"));

        assertThat(changed.startMonth()).isEqualTo(NOW);
        assertThat(plan.activeRules()).singleElement().satisfies(r -> assertThat(r.amount()).isEqualByComparingTo("800"));
        BudgetOverviewResponse overview = plan.overview(12);
        // El mes pasado se juzga con 300 (cumplido); este, con 800
        assertThat(overview.months().getFirst().savingsGoal()).isEqualByComparingTo("300");
        assertThat(overview.months().getFirst().savingsMet()).isTrue();
        assertThat(overview.months().getLast().savingsGoal()).isEqualByComparingTo("800");

        // Quitarlo: deja de aplicar este mes, pero el pasado lo conserva
        plan.delete(changed.id());
        assertThat(plan.activeRules()).isEmpty();
        assertThat(plan.overview(12).months().getFirst().savingsGoal()).isEqualByComparingTo("300");
        assertThat(plan.overview(12).months().getLast().savingsGoal()).isNull();
    }

    @Test
    void categoryLimitsAndHowMuchCanStillBeSpent() {
        Long restaurants = categories.create(new CategoryRequest("Restaurantes", TransactionType.EXPENSE, null, null)).id();
        LocalDate day = NOW.atDay(1);
        transactions.create(new TransactionRequest(TransactionType.INCOME, dec("2000"), null, day, "Nómina", null, null, null, null, null, null));
        transactions.create(new TransactionRequest(TransactionType.EXPENSE, dec("250"), null, day, "Cena", restaurants, null, null, null, null, null));
        transactions.create(new TransactionRequest(TransactionType.EXPENSE, dec("250"), null, day, "Alquiler", null, null, null, null, null, null));
        plan.create(new BudgetRuleRequest(BudgetRuleKind.SAVINGS, null, dec("1000"), null));
        plan.create(new BudgetRuleRequest(BudgetRuleKind.CATEGORY, restaurants, dec("200"), null));

        BudgetOverviewResponse overview = plan.overview(12);

        MonthStatus now = overview.months().getLast();
        assertThat(now.savings()).isEqualByComparingTo("1500");
        assertThat(now.categories()).singleElement().satisfies(c -> {
            assertThat(c.spent()).isEqualByComparingTo("250");
            assertThat(c.remaining()).isEqualByComparingTo("-50");
            assertThat(c.exceeded()).isTrue();
        });
        // 2000 - 500 gastado - 1000 a ahorrar = 500 para lo que queda de mes
        int daysLeft = (int) ChronoUnit.DAYS.between(LocalDate.now(), NOW.atEndOfMonth()) + 1;
        assertThat(overview.current().daysLeft()).isEqualTo(daysLeft);
        assertThat(overview.current().canSpend()).isEqualByComparingTo("500");
        assertThat(overview.current().canSpendPerDay())
                .isEqualByComparingTo(dec("500").divide(BigDecimal.valueOf(daysLeft), 2, java.math.RoundingMode.HALF_UP));
    }

    @Test
    void onlyOneGoalOfEachKindAndOnlyExpenseCategories() {
        Long salary = categories.create(new CategoryRequest("Nomina", TransactionType.INCOME, null, null)).id();
        plan.create(new BudgetRuleRequest(BudgetRuleKind.SAVINGS, null, dec("500"), null));

        assertThatThrownBy(() -> plan.create(new BudgetRuleRequest(BudgetRuleKind.SAVINGS, null, dec("600"), null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> plan.create(new BudgetRuleRequest(BudgetRuleKind.CATEGORY, salary, dec("100"), null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> plan.create(new BudgetRuleRequest(BudgetRuleKind.CATEGORY, null, dec("100"), null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> plan.create(new BudgetRuleRequest(BudgetRuleKind.SAVINGS, null, dec("100"), null)))
                .isInstanceOf(BusinessException.class);
    }

    /** Un ingreso y un gasto el dia 10 de hace `ago` meses. */
    private void month(int ago, String income, String expense) {
        LocalDate day = NOW.minusMonths(ago).atDay(10);
        transactions.create(new TransactionRequest(TransactionType.INCOME, dec(income), null, day, "Nómina", null, null, null, null, null, null));
        transactions.create(new TransactionRequest(TransactionType.EXPENSE, dec(expense), null, day, "Gastos", null, null, null, null, null, null));
    }

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }
}
