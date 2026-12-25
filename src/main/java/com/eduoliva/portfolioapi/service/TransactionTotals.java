package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CategoryTotalResponse;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.AmountRow;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Totales de ingresos o gastos en la moneda base, al cambio de cada dia. A los gastos se les restan las devoluciones. */
@Component
@RequiredArgsConstructor
class TransactionTotals {

    private final TransactionRepository transactionRepository;
    private final ExchangeRateService exchangeRateService;

    BigDecimal total(TransactionType type, LocalDate from, LocalDate to) {
        return byCategory(type, from, to).stream().map(CategoryTotalResponse::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** De mayor a menor. */
    List<CategoryTotalResponse> byCategory(TransactionType type, LocalDate from, LocalDate to) {
        CurrencyConverter converter = exchangeRateService.converter();
        Map<Long, BigDecimal> totals = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (AmountRow row : transactionRepository.sumAmounts(type, from, to)) {
            names.put(row.categoryId(), row.categoryName());
            totals.merge(row.categoryId(), converter.toBase(row.amount(), row.currency(), row.date()), BigDecimal::add);
        }
        if (type == TransactionType.EXPENSE) {
            for (AmountRow row : transactionRepository.sumReimbursements(from, to)) {
                totals.merge(row.categoryId(),
                        converter.toBase(row.amount(), row.currency(), row.date()).negate(), BigDecimal::add);
            }
        }
        return totals.entrySet().stream()
                .map(e -> new CategoryTotalResponse(e.getKey(), names.get(e.getKey()),
                        e.getValue().setScale(2, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(CategoryTotalResponse::total).reversed())
                .toList();
    }
}
