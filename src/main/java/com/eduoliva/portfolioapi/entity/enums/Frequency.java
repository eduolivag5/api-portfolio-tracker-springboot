package com.eduoliva.portfolioapi.entity.enums;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Periodicidad de pagos, cobros e intereses. */
public enum Frequency {
    DAILY(1, ChronoUnit.DAYS, 365),
    WEEKLY(1, ChronoUnit.WEEKS, 52),
    BIWEEKLY(2, ChronoUnit.WEEKS, 26),
    MONTHLY(1, ChronoUnit.MONTHS, 12),
    BIMONTHLY(2, ChronoUnit.MONTHS, 6),
    QUARTERLY(3, ChronoUnit.MONTHS, 4),
    FOUR_MONTHLY(4, ChronoUnit.MONTHS, 3),
    SEMIANNUAL(6, ChronoUnit.MONTHS, 2),
    ANNUAL(12, ChronoUnit.MONTHS, 1);

    private final int step;
    private final ChronoUnit unit;
    private final int timesPerYear;

    Frequency(int step, ChronoUnit unit, int timesPerYear) {
        this.step = step;
        this.unit = unit;
        this.timesPerYear = timesPerYear;
    }

    public BigDecimal timesPerYear() {
        return BigDecimal.valueOf(timesPerYear);
    }

    /**
     * Primera fecha de la serie que empieza en {@code start} que no es anterior a {@code date}.
     * Se calcula siempre desde el inicio para no perder el dia: 31 ene, 28 feb, 31 mar...
     */
    public LocalDate firstOnOrAfter(LocalDate start, LocalDate date) {
        if (!date.isAfter(start)) {
            return start;
        }
        long n = unit.between(start, date) / step;
        LocalDate candidate = start.plus(n * step, unit);
        while (candidate.isBefore(date)) {
            n++;
            candidate = start.plus(n * step, unit);
        }
        return candidate;
    }
}
