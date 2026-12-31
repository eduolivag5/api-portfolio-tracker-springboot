package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.BudgetOverviewResponse;
import com.eduoliva.portfolioapi.dto.BudgetOverviewResponse.CategoryStatus;
import com.eduoliva.portfolioapi.dto.BudgetOverviewResponse.CurrentMonth;
import com.eduoliva.portfolioapi.dto.BudgetOverviewResponse.MonthStatus;
import com.eduoliva.portfolioapi.dto.BudgetRuleRequest;
import com.eduoliva.portfolioapi.dto.BudgetRuleResponse;
import com.eduoliva.portfolioapi.dto.CategoryTotalResponse;
import com.eduoliva.portfolioapi.dto.UpcomingTransactionResponse;
import com.eduoliva.portfolioapi.entity.BudgetRule;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.enums.BudgetRuleKind;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.BudgetRuleRepository;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Objetivos mensuales (ahorrar al menos X, gastar como mucho X en una categoria) y como se van cumpliendo. */
@Service
@RequiredArgsConstructor
@Transactional
public class BudgetPlanService {

    /** Como mucho, estos meses hacia atras en el resumen. */
    static final int MAX_MONTHS = 120;

    private final BudgetRuleRepository ruleRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionTotals totals;
    private final CategoryService categoryService;
    private final RecurringTransactionService recurringService;

    // ---------- Objetivos ----------

    /** Los vigentes: primero el de ahorro y luego los de categoria, por nombre. */
    @Transactional(readOnly = true)
    public List<BudgetRuleResponse> activeRules() {
        return ruleRepository.findAllByOrderByStartMonthAsc().stream()
                .filter(BudgetRule::isActive)
                .sorted(Comparator.comparing((BudgetRule r) -> r.getKind() == BudgetRuleKind.CATEGORY)
                        .thenComparing(r -> r.getCategory() != null ? r.getCategory().getName() : ""))
                .map(BudgetRuleResponse::from)
                .toList();
    }

    public BudgetRuleResponse create(BudgetRuleRequest request) {
        YearMonth current = YearMonth.now();
        YearMonth start = request.startMonth() != null ? request.startMonth() : current;
        if (start.isAfter(current)) {
            throw new BusinessException("El objetivo no puede empezar en un mes futuro");
        }
        Category category = category(request);
        // Un solo objetivo de cada cosa a la vez: ni uno vigente ni uno pasado que se solape con estas fechas
        for (BudgetRule other : sameTarget(request.kind(), category)) {
            if (other.isActive()) {
                throw new BusinessException(request.kind() == BudgetRuleKind.SAVINGS
                        ? "Ya tienes un objetivo de ahorro: cambia su cantidad"
                        : "Ya hay un limite para " + category.getName() + ": cambia su cantidad");
            }
            if (!other.getEndMonth().isBefore(start.atDay(1))) {
                throw new BusinessException("Ya habia un objetivo igual en " + YearMonth.from(other.getEndMonth())
                        + ": empieza despues de ese mes");
            }
        }
        BudgetRule rule = new BudgetRule();
        rule.setKind(request.kind());
        rule.setCategory(category);
        rule.setAmount(request.amount());
        rule.setStartMonth(start.atDay(1));
        return BudgetRuleResponse.from(ruleRepository.save(rule));
    }

    /**
     * Cambia la cantidad desde este mes. Si el objetivo ya valia en meses anteriores, esos se quedan con la cantidad
     * vieja (la regla se cierra en el mes pasado y empieza otra).
     */
    public BudgetRuleResponse updateAmount(Long id, BigDecimal amount) {
        BudgetRule rule = getActive(id);
        LocalDate current = YearMonth.now().atDay(1);
        if (!rule.getStartMonth().isBefore(current)) {
            rule.setAmount(amount);
            return BudgetRuleResponse.from(rule);
        }
        rule.setEndMonth(current.minusMonths(1));
        BudgetRule next = new BudgetRule();
        next.setKind(rule.getKind());
        next.setCategory(rule.getCategory());
        next.setAmount(amount);
        next.setStartMonth(current);
        return BudgetRuleResponse.from(ruleRepository.save(next));
    }

    /** Deja de aplicar desde este mes; los meses pasados se siguen juzgando con el (salvo que empezara este mes). */
    public void delete(Long id) {
        BudgetRule rule = getActive(id);
        LocalDate current = YearMonth.now().atDay(1);
        if (!rule.getStartMonth().isBefore(current)) {
            ruleRepository.delete(rule);
        } else {
            rule.setEndMonth(current.minusMonths(1));
        }
    }

    private Category category(BudgetRuleRequest request) {
        if (request.kind() == BudgetRuleKind.SAVINGS) {
            if (request.categoryId() != null) {
                throw new BusinessException("El objetivo de ahorro no lleva categoria");
            }
            return null;
        }
        if (request.categoryId() == null) {
            throw new BusinessException("Elige la categoria del limite");
        }
        Category category = categoryService.getEntity(request.categoryId());
        if (category.getType() != TransactionType.EXPENSE) {
            throw new BusinessException("Solo se puede poner limite a categorias de gasto");
        }
        return category;
    }

    private List<BudgetRule> sameTarget(BudgetRuleKind kind, Category category) {
        return ruleRepository.findAllByOrderByStartMonthAsc().stream()
                .filter(r -> r.getKind() == kind)
                .filter(r -> kind == BudgetRuleKind.SAVINGS
                        || (r.getCategory() != null && r.getCategory().getId().equals(category.getId())))
                .toList();
    }

    private BudgetRule getActive(Long id) {
        BudgetRule rule = ruleRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Objetivo", id));
        if (!rule.isActive()) {
            throw new BusinessException("Ese objetivo ya no esta vigente");
        }
        return rule;
    }

    // ---------- Resumen ----------

    /** Los ultimos meses (como mucho `months`, desde el primero con movimientos) y el actual con lo que queda. */
    @Transactional(readOnly = true)
    public BudgetOverviewResponse overview(int months) {
        LocalDate today = LocalDate.now();
        YearMonth current = YearMonth.from(today);
        YearMonth first = current.minusMonths(Math.clamp(months, 1, MAX_MONTHS) - 1L);
        YearMonth oldestData = transactionRepository.findFirstByOrderByTransactionDateAsc()
                .map(t -> YearMonth.from(t.getTransactionDate())).orElse(current);
        if (first.isBefore(oldestData)) {
            first = oldestData;
        }
        List<BudgetRule> rules = ruleRepository.findAllByOrderByStartMonthAsc();

        List<MonthStatus> statuses = new ArrayList<>();
        for (YearMonth m = first; !m.isAfter(current); m = m.plusMonths(1)) {
            statuses.add(monthStatus(m, rules, m.isBefore(current)));
        }
        MonthStatus now = statuses.getLast();
        List<MonthStatus> closed = statuses.subList(0, statuses.size() - 1);

        int streak = 0;
        for (int i = closed.size() - 1; i >= 0 && Boolean.TRUE.equals(closed.get(i).allMet()); i--) {
            streak++;
        }
        int evaluated = (int) closed.stream().filter(s -> s.allMet() != null).count();
        int met = (int) closed.stream().filter(s -> Boolean.TRUE.equals(s.allMet())).count();

        return new BudgetOverviewResponse(statuses, currentMonth(today, now), streak, evaluated, met,
                average(closed.stream().map(MonthStatus::savings).toList()),
                average(closed.stream().map(MonthStatus::expense).toList()));
    }

    private MonthStatus monthStatus(YearMonth month, List<BudgetRule> rules, boolean closed) {
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        List<CategoryTotalResponse> byCategory = totals.byCategory(TransactionType.EXPENSE, from, to);
        Map<Long, BigDecimal> spentByCategory = byCategory.stream()
                .filter(c -> c.categoryId() != null)
                .collect(Collectors.toMap(CategoryTotalResponse::categoryId, CategoryTotalResponse::total));
        BigDecimal expense = byCategory.stream().map(CategoryTotalResponse::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal income = totals.total(TransactionType.INCOME, from, to);
        BigDecimal savings = income.subtract(expense);

        BigDecimal goal = rules.stream()
                .filter(r -> r.getKind() == BudgetRuleKind.SAVINGS && r.appliesTo(month))
                .map(BudgetRule::getAmount).findFirst().orElse(null);
        Boolean savingsMet = goal == null || !closed ? null : savings.compareTo(goal) >= 0;

        List<CategoryStatus> categories = rules.stream()
                .filter(r -> r.getKind() == BudgetRuleKind.CATEGORY && r.appliesTo(month) && r.getCategory() != null)
                .map(r -> {
                    BigDecimal spent = spentByCategory.getOrDefault(r.getCategory().getId(), BigDecimal.ZERO);
                    BigDecimal remaining = r.getAmount().subtract(spent);
                    return new CategoryStatus(r.getCategory().getId(), r.getCategory().getName(), r.getCategory().getIcon(),
                            r.getAmount(), spent, remaining, remaining.signum() < 0);
                })
                .sorted(Comparator.comparing(CategoryStatus::categoryName))
                .toList();

        Boolean allMet = null;
        if (closed && (goal != null || !categories.isEmpty())) {
            allMet = !Boolean.FALSE.equals(savingsMet) && categories.stream().noneMatch(CategoryStatus::exceeded);
        }
        return new MonthStatus(month, income, expense, savings, goal, savingsMet, categories, allMet);
    }

    /**
     * Lo que queda del mes: los recurrentes que aun no han pasado y cuanto se puede gastar cada dia sin dejar de
     * cumplir el objetivo de ahorro.
     */
    private CurrentMonth currentMonth(LocalDate today, MonthStatus now) {
        YearMonth month = YearMonth.from(today);
        int daysLeft = (int) ChronoUnit.DAYS.between(today, month.atEndOfMonth()) + 1;
        List<UpcomingTransactionResponse> pending = recurringService.upcoming(daysLeft - 1).stream()
                .filter(u -> YearMonth.from(u.date()).equals(month))
                .toList();
        BigDecimal pendingIncome = sum(pending, TransactionType.INCOME);
        BigDecimal pendingExpense = sum(pending, TransactionType.EXPENSE);
        BigDecimal projected = now.savings().add(pendingIncome).subtract(pendingExpense);
        BigDecimal goal = Objects.requireNonNullElse(now.savingsGoal(), BigDecimal.ZERO);
        BigDecimal canSpend = projected.subtract(goal);
        BigDecimal perDay = canSpend.divide(BigDecimal.valueOf(daysLeft), 2, RoundingMode.HALF_UP);
        return new CurrentMonth(month.lengthOfMonth(), daysLeft, pendingIncome, pendingExpense, projected, canSpend, perDay);
    }

    private static BigDecimal sum(List<UpcomingTransactionResponse> items, TransactionType type) {
        return items.stream().filter(u -> u.type() == type).map(UpcomingTransactionResponse::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal average(List<BigDecimal> values) {
        if (values.isEmpty()) {
            return null;
        }
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }
}
