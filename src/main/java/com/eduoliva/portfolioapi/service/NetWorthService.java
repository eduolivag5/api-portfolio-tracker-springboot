package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.AccountEvolutionResponse;
import com.eduoliva.portfolioapi.dto.CryptoHoldingResponse;
import com.eduoliva.portfolioapi.dto.InvestmentHoldingResponse;
import com.eduoliva.portfolioapi.dto.NetWorthEvolutionResponse;
import com.eduoliva.portfolioapi.dto.NetWorthResponse;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;
import com.eduoliva.portfolioapi.entity.RecurringTransaction;
import com.eduoliva.portfolioapi.entity.RecurringTransfer;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.Transfer;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.repository.AccountBalanceSnapshotRepository;
import com.eduoliva.portfolioapi.repository.AccountRepository;
import com.eduoliva.portfolioapi.repository.RecurringTransactionRepository;
import com.eduoliva.portfolioapi.repository.RecurringTransferRepository;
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
    private final TransactionRepository transactionRepository;
    private final TransferRepository transferRepository;
    private final PlannedMovementService plannedMovementService;
    private final InterestService interestService;
    private final RecurringTransactionRepository recurringTransactionRepository;
    private final RecurringTransferRepository recurringTransferRepository;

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
     * Prevision: parte del patrimonio de hoy y suma lo que cambia cada cuenta activa segun su propia prevision
     * ({@link #accountEvolution}: sus recurrentes y traspasos fijos en sus fechas, lo habitual de sus otros movimientos si
     * tiene 3 meses completos o mas, e intereses), en la parte que es tuya y en la moneda base; las deudas restan. Las
     * inversiones y la cripto se quedan en su valor de hoy, y lo planificado se suma aparte. El intervalo del 80% crece con
     * la raiz del horizonte a partir de lo que varia un mes cualquiera del patrimonio, medido de forma robusta para que
     * un mes atipico no ensanche toda la prevision. Ver {@link #monthlySpread}.
     */
    public NetWorthEvolutionResponse evolution(int months, int forecastMonths) {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        CurrencyConverter converter = exchangeRateService.converter();
        List<Account> allAccounts = accountRepository.findAll();
        // Todo se lee una vez y cada mes se calcula en memoria (antes: una consulta por cuenta y mes)
        Map<Long, Account> accountsById = allAccounts.stream().collect(Collectors.toMap(Account::getId, a -> a));
        AccountData data = accountData(accountsById, converter);
        Map<Long, List<AccountBalanceSnapshot>> snapshots = data.snapshots();
        Map<Long, List<Flow>> flows = data.flows();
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

        List<NetWorthEvolutionResponse.ForecastPoint> forecast = new ArrayList<>();
        Double monthlyChange = null;
        if (!history.isEmpty()) {
            // Lo que cambia cada cuenta segun su propia prevision (recurrentes, lo habitual de sus otros movimientos e
            // intereses), en la parte que es tuya y en la moneda base; las deudas restan
            double[] accountsChange = new double[forecastMonths];
            for (Account a : allAccounts) {
                if (!a.isActive()) {
                    continue; // Como en el patrimonio de hoy
                }
                AccountEvolutionResponse p = project(a, data, SAVINGS_MONTHS + 2, forecastMonths, false, today, converter);
                for (int k = 1; k <= forecastMonths; k++) {
                    BigDecimal delta = p.forecast().get(k).balance().subtract(a.getCurrentBalance());
                    double change = converter.toBase(a.ownedShare(delta), a.getCurrency(), today).doubleValue();
                    accountsChange[k - 1] += a.getType().isLiability() ? -change : change;
                }
            }
            // Margen: lo que varia un mes cualquiera del patrimonio (robusto frente a meses atipicos)
            double spread = spread(history);
            double last = history.getLast().netWorth().doubleValue();
            // Lo planificado se suma aparte: ingresos y gastos que las cuentas aun no conocen. Inversiones y cripto, al valor de hoy
            double[] planned = plannedMovementService.cumulativeNet(currentMonth, forecastMonths);
            for (int k = 1; k <= forecastMonths; k++) {
                double value = last + accountsChange[k - 1] + planned[k - 1];
                double half = Z_80 * spread * Math.sqrt(k);
                forecast.add(new NetWorthEvolutionResponse.ForecastPoint(currentMonth.plusMonths(k).atEndOfMonth(),
                        money(value), money(value - half), money(value + half), money(planned[k - 1])));
            }
            monthlyChange = forecastMonths > 0 ? accountsChange[forecastMonths - 1] / forecastMonths : 0;
        }

        return new NetWorthEvolutionResponse(exchangeRateService.getBaseCurrency(), List.copyOf(history), forecast,
                history.isEmpty() ? "NONE" : "ACCOUNTS", monthlyChange == null ? null : money(monthlyChange));
    }

    /**
     * Saldo de una cuenta a fin de cada uno de los ultimos {@code months} meses (el ultimo punto es hoy), con los
     * intereses cobrados cada mes, y prevision hasta fin del mes dentro de {@code forecastMonths} meses.
     * <p>
     * Prevision: cada mes entra lo habitual (la mediana de lo que entro sin contar intereses en los ultimos
     * {@value #SAVINGS_MONTHS} meses completos; este mes, solo la parte de los dias que quedan) y, si la cuenta da
     * intereses, a fin de mes se suman saldo x TIN / 12 ({@link InterestService}): interes compuesto (los
     * intereses de un mes tambien generan intereses los siguientes), salvo en los depositos, que dan interes simple
     * sobre su capital. Un deposito deja de generar despues de su vencimiento.
     */
    public AccountEvolutionResponse accountEvolution(Long accountId, int months, int forecastMonths) {
        return accountEvolution(accountId, months, forecastMonths, false);
    }

    /**
     * Igual, y con {@code net} los intereses previstos son netos: se descuenta la retencion de Hacienda
     * ({@link InterestService#SAVINGS_WITHHOLDING}) y lo que se reinvierte es lo neto, como cuando el banco la retiene.
     */
    @Transactional(readOnly = true)
    public AccountEvolutionResponse accountEvolution(Long accountId, int months, int forecastMonths, boolean net) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Cuenta", accountId));
        CurrencyConverter converter = exchangeRateService.converter();
        return project(account, accountData(Map.of(accountId, account), converter), months, forecastMonths, net, LocalDate.now(), converter);
    }

    /** Lo que se necesita de las cuentas para su historico y su prevision, leido una sola vez para todas. */
    private record AccountData(Map<Long, List<AccountBalanceSnapshot>> snapshots, Map<Long, List<Flow>> flows,
                               List<RecurringTransaction> recurring, List<RecurringTransfer> recurringTransfers) {
    }

    private AccountData accountData(Map<Long, Account> accounts, CurrencyConverter converter) {
        Map<Long, List<AccountBalanceSnapshot>> snapshots = accounts.size() == 1
                ? Map.of(accounts.keySet().iterator().next(),
                        snapshotRepository.findByAccountIdOrderBySnapshotDateAsc(accounts.keySet().iterator().next()))
                : snapshotRepository.findAllByOrderBySnapshotDateAsc().stream()
                        .collect(Collectors.groupingBy(s -> s.getAccount().getId()));
        return new AccountData(snapshots, flows(accounts, converter),
                recurringTransactionRepository.findByActiveTrueAndNextDateNotNull(),
                recurringTransferRepository.findByActiveTrueAndNextDateNotNull());
    }

    /** Historico y prevision de una cuenta con los datos ya leidos (ver {@link #accountEvolution}). */
    private AccountEvolutionResponse project(Account account, AccountData data, int months, int forecastMonths, boolean net,
                                             LocalDate today, CurrencyConverter converter) {
        Long accountId = account.getId();
        YearMonth currentMonth = YearMonth.from(today);
        List<AccountBalanceSnapshot> snapshots = data.snapshots().getOrDefault(accountId, List.of());
        List<Flow> accountFlows = data.flows().getOrDefault(accountId, List.of());
        LocalDate since = Stream.concat(snapshots.stream().map(AccountBalanceSnapshot::getSnapshotDate), accountFlows.stream().map(Flow::date))
                .min(LocalDate::compareTo).orElse(null);
        History past = new History(Map.of(accountId, snapshots), Map.of(accountId, accountFlows), since, d -> List.of(), d -> List.of());

        // Intereses cobrados por mes (apuntados a mano) y lo que movieron los recurrentes y traspasos fijos
        Map<YearMonth, BigDecimal> interestByMonth = new HashMap<>();
        Map<YearMonth, BigDecimal> recurringByMonth = new HashMap<>();
        for (Flow flow : accountFlows) {
            YearMonth month = YearMonth.from(flow.date());
            if (flow.kind() == FlowKind.INTEREST) {
                interestByMonth.merge(month, flow.amount(), BigDecimal::add);
            } else if (flow.kind() == FlowKind.RECURRING) {
                recurringByMonth.merge(month, account.getType().signed(flow.amount()), BigDecimal::add);
            }
        }

        List<AccountEvolutionResponse.Point> history = new ArrayList<>();
        for (int i = months - 1; i >= 0; i--) {
            YearMonth month = currentMonth.minusMonths(i);
            LocalDate date = i == 0 ? today : month.atEndOfMonth();
            Optional<BigDecimal> balance = i == 0 ? Optional.of(account.getCurrentBalance()) : past.balanceAt(account, date);
            if (balance.isEmpty()) {
                continue; // Antes de que hubiera datos de la cuenta
            }
            history.add(new AccountEvolutionResponse.Point(date, round(balance.get()),
                    round(interestByMonth.getOrDefault(month, BigDecimal.ZERO)),
                    round(recurringByMonth.getOrDefault(month, BigDecimal.ZERO))));
        }

        // Lo habitual al mes sin intereses ni recurrentes (estos se suman aparte, con sus fechas): cambio del saldo de
        // cada mes completo menos sus intereses y lo que movieron los recurrentes
        List<Double> changes = new ArrayList<>();
        for (int i = 1; i < history.size() - 1; i++) {
            AccountEvolutionResponse.Point p = history.get(i);
            changes.add(p.balance().subtract(history.get(i - 1).balance()).subtract(p.interest()).subtract(p.recurring()).doubleValue());
        }
        Map<YearMonth, Double> scheduled = scheduledRecurring(account, currentMonth, currentMonth.plusMonths(forecastMonths), converter, data, today);
        double forecastRecurring = 0;
        List<Double> recent = changes.subList(Math.max(0, changes.size() - SAVINGS_MONTHS), changes.size());
        // Con menos de 3 meses completos no se estima: un ingreso suelto (el dinero con el que se abrio la cuenta, un
        // traspaso extraordinario, un saldo registrado) pareceria lo normal y se repetiria todos los meses
        double contribution = recent.size() < MIN_TREND_POINTS ? 0 : median(recent.stream().mapToDouble(Double::doubleValue).toArray());

        boolean earns = InterestService.earnsInterest(account);
        double monthlyRate = earns ? account.getAnnualInterestRate().doubleValue() / 1200 : 0;
        double balance = account.getCurrentBalance().doubleValue();
        double withoutInterest = balance;
        // Depositos: interes simple sobre el capital, que solo cambia con lo que entra o sale (no con los intereses)
        boolean simple = earns && InterestService.isSimpleInterest(account);
        double principal = simple ? interestService.depositPrincipal(account, today).doubleValue() : 0;
        double forecastInterest = 0;
        List<AccountEvolutionResponse.ForecastPoint> forecast = new ArrayList<>();
        for (int k = 0; k <= forecastMonths; k++) {
            YearMonth month = currentMonth.plusMonths(k);
            double recurring = scheduled.getOrDefault(month, 0.0);
            forecastRecurring += recurring;
            double other = k == 0
                    ? contribution * (month.lengthOfMonth() - today.getDayOfMonth()) / month.lengthOfMonth()
                    : contribution;
            double entering = recurring + other;
            balance += entering;
            withoutInterest += entering;
            principal += entering;
            if (account.getType().isLiability()) {
                balance = Math.max(0, balance); // Una deuda no baja de 0
                withoutInterest = Math.max(0, withoutInterest);
            }
            boolean matured = account.getMaturityDate() != null && account.getMaturityDate().isBefore(month.atDay(1));
            // Compuesto: sobre el saldo, que ya lleva los intereses de los meses anteriores
            double base = simple ? principal : balance;
            double gross = earns && !matured && base > 0 ? base * monthlyRate : 0;
            double interest = Math.round(gross * (net ? 1 - InterestService.SAVINGS_WITHHOLDING : 1) * 100) / 100.0;
            balance += interest;
            forecastInterest += interest;
            forecast.add(new AccountEvolutionResponse.ForecastPoint(month.atEndOfMonth(), money(balance), money(interest),
                    money(recurring), money(other), money(withoutInterest)));
        }

        BigDecimal received = history.stream().map(AccountEvolutionResponse.Point::interest).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new AccountEvolutionResponse(accountId, account.getCurrency(), earns ? account.getAnnualInterestRate() : null,
                money(contribution), recent.size() < MIN_TREND_POINTS ? 0 : recent.size(), money(forecastRecurring), round(received), money(forecastInterest), history, forecast);
    }

    /**
     * Efecto en el saldo de la cuenta de los recurrentes activos y traspasos fijos que aun no se han apuntado, por mes,
     * desde su proxima fecha hasta fin del ultimo mes. Las inversiones recurrentes no tienen cuenta: no cuentan.
     */
    private Map<YearMonth, Double> scheduledRecurring(Account account, YearMonth first, YearMonth last, CurrencyConverter converter,
                                                     AccountData data, LocalDate today) {
        Map<YearMonth, Double> byMonth = new HashMap<>();
        LocalDate end = last.atEndOfMonth();
        for (RecurringTransaction r : data.recurring()) {
            if (r.getAccount() == null || !r.getAccount().getId().equals(account.getId())) {
                continue;
            }
            for (LocalDate d = r.getNextDate(); d != null && !d.isAfter(end); d = r.occurrenceOnOrAfter(d.plusDays(1))) {
                BigDecimal amount = inCurrency(r.getAmount(), r.getCurrency(), account, today, converter);
                BigDecimal flow = r.getType() == TransactionType.INCOME ? amount : amount.negate();
                byMonth.merge(YearMonth.from(d), account.getType().signed(flow).doubleValue(), Double::sum);
            }
        }
        for (RecurringTransfer r : data.recurringTransfers()) {
            boolean out = r.getFromAccount() != null && r.getFromAccount().getId().equals(account.getId());
            boolean in = r.getToAccount() != null && r.getToAccount().getId().equals(account.getId());
            if (out == in) {
                continue; // No es de esta cuenta (o va y vuelve a ella)
            }
            // El importe va en la moneda de la cuenta de origen
            String currency = r.getFromAccount() != null ? r.getFromAccount().getCurrency() : account.getCurrency();
            for (LocalDate d = r.getNextDate(); d != null && !d.isAfter(end); d = r.occurrenceOnOrAfter(d.plusDays(1))) {
                BigDecimal amount = inCurrency(r.getAmount(), currency, account, today, converter);
                byMonth.merge(YearMonth.from(d), account.getType().signed(out ? amount.negate() : amount).doubleValue(), Double::sum);
            }
        }
        byMonth.keySet().removeIf(m -> m.isBefore(first));
        return byMonth;
    }

    private record PointWithData(NetWorthEvolutionResponse.Point point, boolean hasData, boolean hasAccountData) {
    }

    /**
     * Entrada (+) o salida (-) de dinero en una cuenta, en su moneda. createdAt sirve para saber si un movimiento
     * del mismo dia que un saldo anotado ya estaba incluido en el (creado antes) o no (creado despues).
     */
    private record Flow(LocalDate date, Instant createdAt, BigDecimal amount, FlowKind kind) {
    }

    /** Intereses cobrados, lo que genero un recurrente o traspaso fijo, o el resto. */
    private enum FlowKind { INTEREST, RECURRING, OTHER }

    /** Movimientos y traspasos de cada cuenta, leidos una sola vez. */
    private Map<Long, List<Flow>> flows(Map<Long, Account> accounts, CurrencyConverter converter) {
        Map<Long, List<Flow>> flows = new HashMap<>();
        transactionRepository.findAll().forEach(t -> {
            Account a = t.getAccount() == null ? null : accounts.get(t.getAccount().getId());
            if (a != null) {
                BigDecimal amount = inCurrency(t.getAmount(), t.getCurrency(), a, t.getTransactionDate(), converter);
                FlowKind kind = InterestService.isInterest(t) ? FlowKind.INTEREST
                        : t.getRecurringTransaction() != null ? FlowKind.RECURRING : FlowKind.OTHER;
                flows.computeIfAbsent(a.getId(), k -> new ArrayList<>()).add(new Flow(t.getTransactionDate(),
                        t.getCreatedAt(), t.getType() == TransactionType.INCOME ? amount : amount.negate(), kind));
            }
        });
        transferRepository.findAll().forEach(t -> {
            FlowKind kind = t.getRecurringTransfer() != null ? FlowKind.RECURRING : FlowKind.OTHER;
            Account from = t.getFromAccount() == null ? null : accounts.get(t.getFromAccount().getId());
            if (from != null) {
                flows.computeIfAbsent(from.getId(), k -> new ArrayList<>()).add(new Flow(t.getTransferDate(),
                        t.getCreatedAt(), inCurrency(t.getAmount(), t.getCurrency(), from, t.getTransferDate(), converter).negate(), kind));
            }
            Account to = t.getToAccount() == null ? null : accounts.get(t.getToAccount().getId());
            if (to != null) {
                flows.computeIfAbsent(to.getId(), k -> new ArrayList<>()).add(new Flow(t.getTransferDate(),
                        t.getCreatedAt(), inCurrency(t.getReceivedAmount(), t.getReceivedCurrency(), to, t.getTransferDate(), converter), kind));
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

    /** Lo que varia el patrimonio de un mes al siguiente, de forma robusta; 0 con menos de 3 puntos de historico. */
    private static double spread(List<NetWorthEvolutionResponse.Point> history) {
        if (history.size() < MIN_TREND_POINTS) {
            return 0;
        }
        double[] changes = new double[history.size() - 1];
        for (int i = 1; i < history.size(); i++) {
            changes[i - 1] = history.get(i).netWorth().subtract(history.get(i - 1).netWorth()).doubleValue();
        }
        return monthlySpread(changes);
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
