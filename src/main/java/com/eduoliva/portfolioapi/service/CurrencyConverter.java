package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.exception.BusinessException;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.function.Function;

/**
 * Convierte importes entre divisas pasando por la moneda base. Usa el ultimo tipo registrado en o antes de la fecha
 * o, si no hay ninguno, el primero posterior. Carga cada divisa una sola vez: crear uno por operacion.
 */
public final class CurrencyConverter {

    private final String baseCurrency;
    private final Function<String, NavigableMap<LocalDate, BigDecimal>> loader;
    private final Map<String, NavigableMap<LocalDate, BigDecimal>> rates = new HashMap<>();

    CurrencyConverter(String baseCurrency, Function<String, NavigableMap<LocalDate, BigDecimal>> loader) {
        this.baseCurrency = baseCurrency;
        this.loader = loader;
    }

    /** Sin redondear, para no acumular errores al sumar. */
    public BigDecimal toBase(BigDecimal amount, String currency, LocalDate date) {
        return convert(amount, currency, baseCurrency, date);
    }

    /** Sin redondear. */
    public BigDecimal convert(BigDecimal amount, String from, String to, LocalDate date) {
        if (from.equals(to)) {
            return amount;
        }
        return amount.multiply(rate(from, date)).divide(rate(to, date), MathContext.DECIMAL128);
    }

    /** Si hay algun tipo de cambio para la divisa. */
    public boolean supports(String currency) {
        return baseCurrency.equals(currency) || !ratesOf(currency).isEmpty();
    }

    private BigDecimal rate(String currency, LocalDate date) {
        if (baseCurrency.equals(currency)) {
            return BigDecimal.ONE;
        }
        NavigableMap<LocalDate, BigDecimal> known = ratesOf(currency);
        if (known.isEmpty()) {
            throw new BusinessException("Falta el tipo de cambio de " + currency
                    + ". Registralo con PUT /api/exchange-rates/" + currency);
        }
        Map.Entry<LocalDate, BigDecimal> entry = known.floorEntry(date);
        return (entry != null ? entry : known.firstEntry()).getValue();
    }

    private NavigableMap<LocalDate, BigDecimal> ratesOf(String currency) {
        return rates.computeIfAbsent(currency, loader);
    }
}
