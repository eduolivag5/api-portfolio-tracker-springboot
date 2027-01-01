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
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import com.eduoliva.portfolioapi.repository.TransferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
    private final TransactionRepository transactionRepository;
    private final TransferRepository transferRepository;
    private final PlannedMovementService plannedMovementService;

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
        Map<Long, Account> accountsById = allAccounts.stream().collect(Collectors.toMap(Account::getId, a -> a));
        Map<Long, List<Flow>> flows = flows(accountsById, converter);
        // Desde cuando hay datos de las cuentas: el primer saldo anotado o el primer movimiento o traspaso de una cuenta
        LocalDate accountsSince = Stream.concat(
                        snapshots.values().stream().flatMap(List::stream).map(AccountBalanceSnapshot::getSnapshotDate),
                        flows.values().stream().flatMap(List::stream).map(Flow::date))
                .min(LocalDate::compareTo).orElse(null);
        History past = new History(snapshots, flows, accountsSince, investmentService.holdingsTimeline(),
                cryptoService.holdingsTimeline());

        List<NetWorthEvolutionResponse.Point> points = new ArrayList<>();
        List<Boolean> withData = new ArrayList<>();
        for (int i = months - 1; i >= 1; i--) {
            LocalDate end = currentMonth.minusMonths(i).atEndOfMonth();
            PointWithData p = pointAt(end, allAccounts, converter, past);
            points.add(p.point());
            // Con cuentas, el historico empieza cuando hay datos de ellas: un mes solo con cripto o inversiones
            // pareceria una caida del patrimonio, cuando es que las cuentas aun no se llevaban
            withData.add(accountsSince != null ? p.hasAccountData() : p.hasData());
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
            // Lo planificado se suma aparte de la tendencia: ingresos y gastos que el historico no conoce
            double[] planned = plannedMovementService.cumulativeNet(currentMonth, forecastMonths);
            for (int k = 1; k <= forecastMonths; k++) {
                double value = last + estimate.monthlyChange() * k + planned[k - 1];
                double half = Z_80 * estimate.spread() * Math.sqrt(k);
                forecast.add(new NetWorthEvolutionResponse.ForecastPoint(currentMonth.plusMonths(k).atEndOfMonth(),
                        money(value), money(value - half), money(value + half), money(planned[k - 1])));
            }
        }

        return new NetWorthEvolutionResponse(exchangeRateService.getBaseCurrency(), List.copyOf(history), forecast,
                estimate == null ? "NONE" : estimate.method(),
                estimate == null ? null : money(estimate.monthlyChange()));
    }

    private record PointWithData(NetWorthEvolutionResponse.Point point, boolean hasData, boolean hasAccountData) {
    }

    /**
     * Entrada (+) o salida (-) de dinero en una cuenta, en su moneda. createdAt sirve para saber si un movimiento
     * del mismo dia que un saldo anotado ya estaba incluido en el (creado antes) o no (creado despues).
     */
    private record Flow(LocalDate date, Instant createdAt, BigDecimal amount) {
    }

    /** Movimientos y traspasos de cada cuenta, leidos una sola vez. */
    private Map<Long, List<Flow>> flows(Map<Long, Account> accounts, CurrencyConverter converter) {
        Map<Long, List<Flow>> flows = new HashMap<>();
        transactionRepository.findAll().forEach(t -> {
            Account a = t.getAccount() == null ? null : accounts.get(t.getAccount().getId());
            if (a != null) {
                BigDecimal amount = inCurrency(t.getAmount(), t.getCurrency(), a, t.getTransactionDate(), converter);
                flows.computeIfAbsent(a.getId(), k -> new ArrayList<>()).add(new Flow(t.getTransactionDate(),
                        t.getCreatedAt(), t.getType() == TransactionType.INCOME ? amount : amount.negate()));
            }
        });
        transferRepository.findAll().forEach(t -> {
            Account from = t.getFromAccount() == null ? null : accounts.get(t.getFromAccount().getId());
            if (from != null) {
                flows.computeIfAbsent(from.getId(), k -> new ArrayList<>()).add(new Flow(t.getTransferDate(),
                        t.getCreatedAt(), inCurrency(t.getAmount(), t.getCurrency(), from, t.getTransferDate(), converter).negate()));
            }
            Account to = t.getToAccount() == null ? null : accounts.get(t.getToAccount().getId());
            if (to != null) {
                flows.computeIfAbsent(to.getId(), k -> new ArrayList<>()).add(new Flow(t.getTransferDate(),
                        t.getCreatedAt(), inCurrency(t.getReceivedAmount(), t.getReceivedCurrency(), to, t.getTransferDate(), converter)));
            }
        });
        return flows;
    }

    private static BigDecimal inCurrency(BigDecimal amount, String currency, Account account, LocalDate date,
                                         CurrencyConverter converter) {
        if (currency == null || currency.equals(account.getCurrency())) {
            return amount;
        }
        return converter.convert(amount, currency, account.getCurrency(), date);
    }

    /** Variacion mensual estimada y dispersion (desviacion tipica de los meses) que se usa para el intervalo. */
    private record Estimate(String method, double monthlyChange, double spread) {
    }

    /** Datos ya leidos para calcular el patrimonio de meses pasados sin volver a la base de datos. */
    private record History(Map<Long, List<AccountBalanceSnapshot>> snapshotsByAccount,
                           Map<Long, List<Flow>> flowsByAccount,
                           LocalDate accountsSince,
                           Function<LocalDate, List<InvestmentHoldingResponse>> investments,
                           Function<LocalDate, List<CryptoHoldingResponse>> crypto) {

        /**
         * Saldo de la cuenta al acabar el dia indicado (en el criterio del saldo actual: lo anotado a mano mas lo que
         * ha pasado despues). Con un saldo anotado en o antes de la fecha, ese saldo mas los movimientos posteriores
         * hasta la fecha. Si solo hay saldos anotados despues (se fijo el saldo mas tarde y se han ido metiendo
         * movimientos antiguos), se va hacia atras: el primero de ellos menos lo que entro y salio entre medias.
         * Vacio antes de que haya datos de ninguna cuenta o de que se abriera la cuenta.
         */
        Optional<BigDecimal> balanceAt(Account account, LocalDate date) {
            if (accountsSince == null || date.isBefore(accountsSince)
                    || (account.getOpeningDate() != null && account.getOpeningDate().isAfter(date))) {
                return Optional.empty();
            }
            List<AccountBalanceSnapshot> snapshots = snapshotsByAccount.getOrDefault(account.getId(), List.of());
            AccountBalanceSnapshot last = null;
            AccountBalanceSnapshot next = null;
            for (AccountBalanceSnapshot s : snapshots) {
                if (s.getSnapshotDate().isAfter(date)) {
                    next = s;
                    break;
                }
                last = s;
            }
            List<Flow> flows = flowsByAccount.getOrDefault(account.getId(), List.of());
            if (last != null) {
                AccountBalanceSnapshot anchor = last;
                BigDecimal after = flows.stream()
                        .filter(f -> isAfter(f, anchor) && !f.date().isAfter(date))
                        .map(Flow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
                return Optional.of(anchor.getBalance().add(account.getType().signed(after)));
            }
            if (next != null) {
                AccountBalanceSnapshot anchor = next;
                BigDecimal between = flows.stream()
                        .filter(f -> f.date().isAfter(date) && !isAfter(f, anchor))
                        .map(Flow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
                return Optional.of(anchor.getBalance().subtract(account.getType().signed(between)));
            }
            return Optional.empty();
        }

        /** Si el movimiento es posterior al saldo anotado (de un dia siguiente, o del mismo dia pero creado despues). */
        private static boolean isAfter(Flow f, AccountBalanceSnapshot anchor) {
            return f.date().isAfter(anchor.getSnapshotDate()) || (f.date().equals(anchor.getSnapshotDate())
                    && f.createdAt() != null && anchor.getUpdatedAt() != null && !f.createdAt().isBefore(anchor.getUpdatedAt()));
        }
    }

    private PointWithData pointAt(LocalDate date, List<Account> accounts, CurrencyConverter converter, History past) {
        boolean hasData = false;
        BigDecimal assets = BigDecimal.ZERO;
        BigDecimal debts = BigDecimal.ZERO;
        for (Account a : accounts) {
            var accountBalance = past.balanceAt(a, date);
            if (accountBalance.isEmpty()) {
                continue;
            }
            hasData = true;
            BigDecimal balance = converter.toBase(a.ownedShare(accountBalance.get()), a.getCurrency(), date);
            if (a.getType().isLiability()) {
                debts = debts.add(balance);
            } else {
                assets = assets.add(balance);
            }
        }

        boolean hasAccountData = hasData;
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
                assets.add(investments).add(crypto).subtract(debts)), hasData, hasAccountData);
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
