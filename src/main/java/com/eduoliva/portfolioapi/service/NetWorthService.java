package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CryptoHoldingResponse;
import com.eduoliva.portfolioapi.dto.InvestmentHoldingResponse;
import com.eduoliva.portfolioapi.dto.NetWorthEvolutionResponse;
import com.eduoliva.portfolioapi.dto.NetWorthResponse;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.AccountBalanceSnapshotRepository;
import com.eduoliva.portfolioapi.repository.AccountRepository;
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
@Transactional(readOnly = true)
public class NetWorthService {

    /** z de una normal para un intervalo central del 80%. */
    private static final double Z_80 = 1.2816;
    /** Meses completos de movimientos que se usan para estimar el ahorro medio cuando hay poco historico. */
    private static final int SAVINGS_MONTHS = 6;
    /** Meses de historico con datos a partir de los que la prevision sigue la tendencia del propio historico. */
    private static final int MIN_TREND_POINTS = 3;

    private final AccountRepository accountRepository;
    private final AccountBalanceSnapshotRepository snapshotRepository;
    private final InvestmentAssetService investmentService;
    private final CryptoAssetService cryptoService;
    private final ExchangeRateService exchangeRateService;
    private final TransactionTotals totals;

    public NetWorthResponse current() {
        LocalDate today = LocalDate.now();
        CurrencyConverter converter = exchangeRateService.converter();
        List<String> withoutPrice = new ArrayList<>();

        BigDecimal accounts = BigDecimal.ZERO;
        BigDecimal debts = BigDecimal.ZERO;
        for (Account a : accountRepository.findByActiveTrueOrderByNameAsc()) {
            BigDecimal balance = converter.toBase(a.ownedShare(a.getCurrentBalance()), a.getCurrency(), today);
            if (a.getType().isLiability()) {
                debts = debts.add(balance);
            } else {
                accounts = accounts.add(balance);
            }
        }

        BigDecimal investments = BigDecimal.ZERO;
        for (InvestmentHoldingResponse h : investmentService.holdings()) {
            if (h.currentValue() != null) {
                investments = investments.add(converter.toBase(h.currentValue(), h.currency(), today));
            } else if (h.quantity().signum() != 0) {
                withoutPrice.add(h.symbol());
            }
        }

        BigDecimal crypto = BigDecimal.ZERO;
        for (CryptoHoldingResponse h : cryptoService.holdings()) {
            if (h.currentValue() != null) {
                crypto = crypto.add(converter.toBase(h.currentValue(), h.currency(), today));
            } else if (h.quantity().signum() != 0) {
                withoutPrice.add(h.symbol());
            }
        }

        accounts = round(accounts);
        investments = round(investments);
        crypto = round(crypto);
        debts = round(debts);
        return new NetWorthResponse(today, exchangeRateService.getBaseCurrency(), accounts, investments, crypto, debts,
                accounts.add(investments).add(crypto).subtract(debts), withoutPrice);
    }

    // ---------- Evolucion y prevision ----------

    /**
     * Patrimonio a fin de cada uno de los ultimos {@code months} meses (el ultimo punto es hoy) y prevision
     * para los {@code forecastMonths} siguientes.
     * <p>
     * Historico: cada cuenta cuenta con su ultimo saldo registrado hasta esa fecha (como en los resumenes mensuales),
     * solo en la parte que es tuya segun su porcentaje de propiedad actual,
     * y las inversiones y criptomonedas con las operaciones hasta esa fecha, valoradas al precio actual porque no se
     * guarda un historico de precios. El punto de hoy coincide con {@link #current()}.
     * <p>
     * Prevision: parte del patrimonio de hoy y suma cada mes una variacion constante. Con {@value #MIN_TREND_POINTS}
     * meses o mas de historico, la pendiente de su recta de regresion; si no, el ahorro medio mensual (ingresos menos
     * gastos) de los ultimos {@value #SAVINGS_MONTHS} meses completos con movimientos. El intervalo del 80% crece con
     * la raiz del horizonte (paseo aleatorio con deriva) a partir de la dispersion observada.
     */
    public NetWorthEvolutionResponse evolution(int months, int forecastMonths) {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        CurrencyConverter converter = exchangeRateService.converter();
        List<Account> allAccounts = accountRepository.findAll();

        List<NetWorthEvolutionResponse.Point> points = new ArrayList<>();
        List<Boolean> withData = new ArrayList<>();
        for (int i = months - 1; i >= 1; i--) {
            LocalDate end = currentMonth.minusMonths(i).atEndOfMonth();
            PointWithData p = pointAt(end, allAccounts, converter);
            points.add(p.point());
            withData.add(p.hasData());
        }
        NetWorthResponse now = current();
        points.add(new NetWorthEvolutionResponse.Point(today, now.accounts(), now.investments(), now.crypto(),
                now.debts(), now.netWorth()));
        withData.add(withData.contains(true) || !allAccounts.isEmpty() || now.netWorth().signum() != 0);

        // El historico empieza en el primer mes con datos: los meses anteriores no son "0 €", es que no habia nada
        int first = withData.indexOf(true);
        List<NetWorthEvolutionResponse.Point> history = first < 0 ? List.of() : points.subList(first, points.size());

        Estimate estimate = estimate(history, currentMonth);
        List<NetWorthEvolutionResponse.ForecastPoint> forecast = new ArrayList<>();
        if (estimate != null && !history.isEmpty()) {
            double last = history.getLast().netWorth().doubleValue();
            for (int k = 1; k <= forecastMonths; k++) {
                double value = last + estimate.monthlyChange() * k;
                double half = Z_80 * estimate.spread() * Math.sqrt(k);
                forecast.add(new NetWorthEvolutionResponse.ForecastPoint(currentMonth.plusMonths(k).atEndOfMonth(),
                        money(value), money(value - half), money(value + half)));
            }
        }

        return new NetWorthEvolutionResponse(exchangeRateService.getBaseCurrency(), List.copyOf(history), forecast,
                estimate == null ? "NONE" : estimate.method(),
                estimate == null ? null : money(estimate.monthlyChange()));
    }

    private record PointWithData(NetWorthEvolutionResponse.Point point, boolean hasData) {
    }

    /** Variacion mensual estimada y dispersion (desviacion tipica de los meses) que se usa para el intervalo. */
    private record Estimate(String method, double monthlyChange, double spread) {
    }

    private PointWithData pointAt(LocalDate date, List<Account> accounts, CurrencyConverter converter) {
        boolean hasData = false;
        BigDecimal assets = BigDecimal.ZERO;
        BigDecimal debts = BigDecimal.ZERO;
        for (Account a : accounts) {
            var snapshot = snapshotRepository.findFirstByAccountIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(a.getId(), date);
            if (snapshot.isEmpty()) {
                continue;
            }
            hasData = true;
            BigDecimal balance = converter.toBase(a.ownedShare(snapshot.get().getBalance()), a.getCurrency(), date);
            if (a.getType().isLiability()) {
                debts = debts.add(balance);
            } else {
                assets = assets.add(balance);
            }
        }

        BigDecimal investments = BigDecimal.ZERO;
        for (InvestmentHoldingResponse h : investmentService.holdingsAt(date)) {
            hasData |= h.quantity().signum() != 0;
            if (h.currentValue() != null) {
                investments = investments.add(converter.toBase(h.currentValue(), h.currency(), date));
            }
        }

        BigDecimal crypto = BigDecimal.ZERO;
        for (CryptoHoldingResponse h : cryptoService.holdingsAt(date)) {
            hasData |= h.quantity().signum() != 0;
            if (h.currentValue() != null) {
                crypto = crypto.add(converter.toBase(h.currentValue(), h.currency(), date));
            }
        }

        assets = round(assets);
        investments = round(investments);
        crypto = round(crypto);
        debts = round(debts);
        return new PointWithData(new NetWorthEvolutionResponse.Point(date, assets, investments, crypto, debts,
                assets.add(investments).add(crypto).subtract(debts)), hasData);
    }

    private Estimate estimate(List<NetWorthEvolutionResponse.Point> history, YearMonth currentMonth) {
        if (history.size() >= MIN_TREND_POINTS) {
            double[] y = history.stream().mapToDouble(p -> p.netWorth().doubleValue()).toArray();
            int n = y.length;
            double meanX = (n - 1) / 2.0;
            double meanY = 0;
            for (double v : y) meanY += v;
            meanY /= n;
            double sxy = 0;
            double sxx = 0;
            for (int i = 0; i < n; i++) {
                sxy += (i - meanX) * (y[i] - meanY);
                sxx += (i - meanX) * (i - meanX);
            }
            double slope = sxy / sxx;
            double intercept = meanY - slope * meanX;
            double sse = 0;
            for (int i = 0; i < n; i++) {
                double residual = y[i] - (intercept + slope * i);
                sse += residual * residual;
            }
            return new Estimate("TREND", slope, Math.sqrt(sse / (n - 2)));
        }

        List<Double> savings = new ArrayList<>();
        for (int i = 1; i <= SAVINGS_MONTHS; i++) {
            YearMonth ym = currentMonth.minusMonths(i);
            BigDecimal income = totals.total(TransactionType.INCOME, ym.atDay(1), ym.atEndOfMonth());
            BigDecimal expenses = totals.total(TransactionType.EXPENSE, ym.atDay(1), ym.atEndOfMonth());
            if (income.signum() != 0 || expenses.signum() != 0) {
                savings.add(income.subtract(expenses).doubleValue());
            }
        }
        if (savings.isEmpty()) {
            return null;
        }
        double mean = savings.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double variance = savings.size() < 2 ? 0
                : savings.stream().mapToDouble(s -> (s - mean) * (s - mean)).sum() / (savings.size() - 1);
        return new Estimate("SAVINGS", mean, Math.sqrt(variance));
    }

    private static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal round(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
