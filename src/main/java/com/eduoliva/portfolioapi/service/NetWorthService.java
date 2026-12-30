package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CryptoHoldingResponse;
import com.eduoliva.portfolioapi.dto.InvestmentHoldingResponse;
import com.eduoliva.portfolioapi.dto.NetWorthEvolutionResponse;
import com.eduoliva.portfolioapi.dto.NetWorthResponse;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;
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
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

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
     * la raiz del horizonte (paseo aleatorio con deriva) a partir de lo que varia un mes cualquiera: la dispersion de
     * los cambios mensuales (o del ahorro mensual), medida de forma robusta para que un mes atipico (una paga extra,
     * una compra grande, una cuenta registrada tarde) no ensanche toda la prevision. Ver {@link #monthlySpread}.
     */
    public NetWorthEvolutionResponse evolution(int months, int forecastMonths) {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        CurrencyConverter converter = exchangeRateService.converter();
        List<Account> allAccounts = accountRepository.findAll();
        // Todo se lee una vez y cada mes se calcula en memoria (antes: una consulta por cuenta y mes)
        Map<Long, List<AccountBalanceSnapshot>> snapshots = snapshotRepository.findAllByOrderBySnapshotDateAsc().stream()
                .collect(Collectors.groupingBy(s -> s.getAccount().getId()));
        History past = new History(snapshots, investmentService.holdingsTimeline(), cryptoService.holdingsTimeline());

        List<NetWorthEvolutionResponse.Point> points = new ArrayList<>();
        List<Boolean> withData = new ArrayList<>();
        for (int i = months - 1; i >= 1; i--) {
            LocalDate end = currentMonth.minusMonths(i).atEndOfMonth();
            PointWithData p = pointAt(end, allAccounts, converter, past);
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

    /** Datos ya leidos para calcular el patrimonio de meses pasados sin volver a la base de datos. */
    private record History(Map<Long, List<AccountBalanceSnapshot>> snapshotsByAccount,
                           Function<LocalDate, List<InvestmentHoldingResponse>> investments,
                           Function<LocalDate, List<CryptoHoldingResponse>> crypto) {

        /** Ultimo saldo registrado de la cuenta en o antes de la fecha (los saldos van del mas antiguo al mas reciente). */
        Optional<AccountBalanceSnapshot> lastSnapshot(Long accountId, LocalDate date) {
            AccountBalanceSnapshot last = null;
            for (AccountBalanceSnapshot s : snapshotsByAccount.getOrDefault(accountId, List.of())) {
                if (s.getSnapshotDate().isAfter(date)) {
                    break;
                }
                last = s;
            }
            return Optional.ofNullable(last);
        }
    }

    private PointWithData pointAt(LocalDate date, List<Account> accounts, CurrencyConverter converter, History past) {
        boolean hasData = false;
        BigDecimal assets = BigDecimal.ZERO;
        BigDecimal debts = BigDecimal.ZERO;
        for (Account a : accounts) {
            var snapshot = past.lastSnapshot(a.getId(), date);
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
        for (InvestmentHoldingResponse h : past.investments().apply(date)) {
            hasData |= h.quantity().signum() != 0;
            if (h.currentValue() != null) {
                investments = investments.add(converter.toBase(h.currentValue(), h.currency(), date));
            }
        }

        BigDecimal crypto = BigDecimal.ZERO;
        for (CryptoHoldingResponse h : past.crypto().apply(date)) {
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
            // Lo que cambia el patrimonio de un mes al siguiente (no la distancia a la recta, que se acumula mes a mes)
            double[] changes = new double[n - 1];
            for (int i = 1; i < n; i++) {
                changes[i - 1] = y[i] - y[i - 1];
            }
            return new Estimate("TREND", slope, monthlySpread(changes));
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
        return new Estimate("SAVINGS", mean, monthlySpread(savings.stream().mapToDouble(Double::doubleValue).toArray()));
    }

    /**
     * Desviacion tipica de un mes cualquiera, robusta frente a meses atipicos: 1,4826 x la mediana de las desviaciones
     * absolutas respecto a la mediana (MAD), que en una normal equivale a la desviacion tipica pero no se dispara por
     * un valor extremo. Si la mayoria de meses son iguales (MAD = 0), usa la desviacion media absoluta (x 1,2533),
     * para no dar un intervalo nulo cuando si hay algun mes distinto.
     */
    static double monthlySpread(double[] values) {
        if (values.length < 2) {
            return 0;
        }
        double median = median(values);
        double[] deviations = new double[values.length];
        double sumDeviation = 0;
        for (int i = 0; i < values.length; i++) {
            deviations[i] = Math.abs(values[i] - median);
            sumDeviation += deviations[i];
        }
        double mad = median(deviations);
        return mad > 0 ? 1.4826 * mad : 1.2533 * sumDeviation / values.length;
    }

    private static double median(double[] values) {
        double[] sorted = values.clone();
        java.util.Arrays.sort(sorted);
        int mid = sorted.length / 2;
        return sorted.length % 2 == 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
    }

    private static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal round(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
