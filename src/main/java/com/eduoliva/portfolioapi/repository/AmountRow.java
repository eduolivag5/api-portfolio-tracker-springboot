package com.eduoliva.portfolioapi.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Suma de movimientos de una categoria (null = sin categoria), moneda y dia. */
public record AmountRow(Long categoryId, String categoryName, String currency, LocalDate date, BigDecimal amount) {
}
