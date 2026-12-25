package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.BudgetRequest;
import com.eduoliva.portfolioapi.dto.BudgetResponse;
import com.eduoliva.portfolioapi.dto.BudgetStatusResponse;
import com.eduoliva.portfolioapi.dto.CategoryTotalResponse;
import com.eduoliva.portfolioapi.entity.Budget;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.BudgetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class BudgetService {

    private final BudgetRepository budgetRepository;
    private final TransactionTotals totals;
    private final CategoryService categoryService;

    @Transactional(readOnly = true)
    public List<BudgetResponse> findAll(Integer year, Integer month) {
        List<Budget> budgets = (year != null && month != null)
                ? budgetRepository.findByYearAndMonth(year, month)
                : budgetRepository.findAllByOrderByYearDescMonthDesc();
        return budgets.stream().map(BudgetResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public BudgetResponse findById(Long id) {
        return BudgetResponse.from(getEntity(id));
    }

    /** Compara cada presupuesto del mes con lo gastado realmente en su categoria. */
    @Transactional(readOnly = true)
    public List<BudgetStatusResponse> status(int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        Map<Long, BigDecimal> spentByCategory = totals
                .byCategory(TransactionType.EXPENSE, ym.atDay(1), ym.atEndOfMonth()).stream()
                .filter(t -> t.categoryId() != null)
                .collect(Collectors.toMap(CategoryTotalResponse::categoryId, CategoryTotalResponse::total));
        return budgetRepository.findByYearAndMonth(year, month).stream().map(b -> {
            BigDecimal spent = spentByCategory.getOrDefault(b.getCategory().getId(), BigDecimal.ZERO);
            BigDecimal remaining = b.getAmountLimit().subtract(spent);
            BigDecimal pct = spent.multiply(BigDecimal.valueOf(100))
                    .divide(b.getAmountLimit(), 2, RoundingMode.HALF_UP);
            return new BudgetStatusResponse(b.getId(), b.getCategory().getId(), b.getCategory().getName(),
                    b.getYear(), b.getMonth(), b.getAmountLimit(), spent, remaining, pct,
                    remaining.signum() < 0);
        }).toList();
    }

    public BudgetResponse create(BudgetRequest request) {
        if (budgetRepository.existsByCategoryIdAndYearAndMonth(request.categoryId(), request.year(), request.month())) {
            throw new BusinessException("Ya existe un presupuesto para esa categoria y mes");
        }
        Budget budget = new Budget();
        apply(budget, request);
        return BudgetResponse.from(budgetRepository.save(budget));
    }

    public BudgetResponse update(Long id, BudgetRequest request) {
        Budget budget = getEntity(id);
        if (budgetRepository.existsByCategoryIdAndYearAndMonthAndIdNot(
                request.categoryId(), request.year(), request.month(), id)) {
            throw new BusinessException("Ya existe un presupuesto para esa categoria y mes");
        }
        apply(budget, request);
        return BudgetResponse.from(budget);
    }

    public void delete(Long id) {
        budgetRepository.delete(getEntity(id));
    }

    private Budget getEntity(Long id) {
        return budgetRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Presupuesto", id));
    }

    private void apply(Budget budget, BudgetRequest request) {
        Category category = categoryService.getEntity(request.categoryId());
        if (category.getType() != TransactionType.EXPENSE) {
            throw new BusinessException("Solo se pueden presupuestar categorias de gasto");
        }
        budget.setCategory(category);
        budget.setYear(request.year());
        budget.setMonth(request.month());
        budget.setAmountLimit(request.amountLimit());
        budget.setNotes(request.notes());
    }
}
