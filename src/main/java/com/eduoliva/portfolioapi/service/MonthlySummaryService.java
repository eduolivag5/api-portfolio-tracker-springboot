package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.MonthlySummaryResponse;
import com.eduoliva.portfolioapi.entity.MonthlySummary;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.AccountBalanceSnapshotRepository;
import com.eduoliva.portfolioapi.repository.AccountRepository;
import com.eduoliva.portfolioapi.repository.MonthlySummaryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class MonthlySummaryService {

    private final MonthlySummaryRepository summaryRepository;
    private final TransactionTotals totals;
    private final ExchangeRateService exchangeRateService;
    private final AccountRepository accountRepository;
    private final AccountBalanceSnapshotRepository snapshotRepository;

    /** Evolucion de los ultimos N meses (incluido el actual) tal y como esta guardada. */
    @Transactional(readOnly = true)
    public List<MonthlySummaryResponse> evolution(int months) {
        YearMonth to = YearMonth.now();
        YearMonth from = to.minusMonths(months - 1L);
        return summaryRepository.findBetweenPeriods(toPeriod(from), toPeriod(to)).stream()
                .map(MonthlySummaryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MonthlySummaryResponse find(int year, int month) {
        return summaryRepository.findByYearAndMonth(year, month)
                .map(MonthlySummaryResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Resumen mensual", year + "-" + month));
    }

    /** Recalcula (o crea) el resumen de un mes a partir de movimientos y saldos. */
    public MonthlySummaryResponse recalculate(int year, int month) {
        return MonthlySummaryResponse.from(recalculateEntity(YearMonth.of(year, month)));
    }

    /** Recalcula los ultimos N meses (incluido el actual). */
    public List<MonthlySummaryResponse> recalculateLast(int months) {
        YearMonth current = YearMonth.now().minusMonths(months - 1L);
        List<MonthlySummaryResponse> result = new ArrayList<>();
        for (int i = 0; i < months; i++) {
            result.add(MonthlySummaryResponse.from(recalculateEntity(current)));
            current = current.plusMonths(1);
        }
        return result;
    }

    public MonthlySummaryResponse updateNotes(int year, int month, String notes) {
        MonthlySummary summary = summaryRepository.findByYearAndMonth(year, month)
                .orElseThrow(() -> new ResourceNotFoundException("Resumen mensual", year + "-" + month));
        summary.setNotes(notes);
        return MonthlySummaryResponse.from(summary);
    }

    private MonthlySummary recalculateEntity(YearMonth ym) {
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        BigDecimal income = totals.total(TransactionType.INCOME, start, end);
        BigDecimal expenses = totals.total(TransactionType.EXPENSE, start, end);
        BigDecimal net = income.subtract(expenses);
        BigDecimal savingsRate = income.signum() > 0
                ? net.multiply(BigDecimal.valueOf(100)).divide(income, 2, RoundingMode.HALF_UP)
                : null;

        CurrencyConverter converter = exchangeRateService.converter();
        BigDecimal accountsBalance = accountRepository.findAll().stream()
                .map(a -> snapshotRepository
                        .findFirstByAccountIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(a.getId(), end)
                        .map(s -> converter.toBase(a.ownedShare(a.getType().signed(s.getBalance())), a.getCurrency(), end))
                        .orElse(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        MonthlySummary summary = summaryRepository.findByYearAndMonth(ym.getYear(), ym.getMonthValue())
                .orElseGet(() -> {
                    MonthlySummary s = new MonthlySummary();
                    s.setYear(ym.getYear());
                    s.setMonth(ym.getMonthValue());
                    return s;
                });
        summary.setTotalIncome(income);
        summary.setTotalExpenses(expenses);
        summary.setNetSavings(net);
        summary.setSavingsRate(savingsRate);
        summary.setAccountsBalance(accountsBalance);
        return summaryRepository.save(summary);
    }

    private static int toPeriod(YearMonth ym) {
        return ym.getYear() * 100 + ym.getMonthValue();
    }
}
