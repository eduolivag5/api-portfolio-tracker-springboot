package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.RecurringSummaryResponse;
import com.eduoliva.portfolioapi.dto.RecurringTransactionRequest;
import com.eduoliva.portfolioapi.dto.RecurringTransactionResponse;
import com.eduoliva.portfolioapi.dto.TransactionResponse;
import com.eduoliva.portfolioapi.dto.UpcomingTransactionResponse;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.RecurringTransaction;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.RecurringTransactionRepository;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class RecurringTransactionService {

    /**
     * Al empezar un recurrente con fecha de inicio pasada, se recuperan las repeticiones de los ultimos dias (ej. la
     * nomina del dia 27 si se crea el 31). Las de antes no: solo fijan el dia, para no llenar la lista de golpe.
     */
    static final int CATCH_UP_DAYS = 31;

    /** Una repeticion apuntada a mano se reconoce aunque su fecha se desvie hasta estos dias. */
    static final int MATCH_DAYS = 3;

    private final RecurringTransactionRepository recurringRepository;
    private final TransactionRepository transactionRepository;
    private final CategoryService categoryService;
    private final AccountService accountService;
    private final AccountBalanceService balanceService;

    @Transactional(readOnly = true)
    public List<RecurringTransactionResponse> findAll(Boolean subscription, Boolean active, TransactionType type) {
        return recurringRepository.findAllByOrderByDescriptionAsc().stream()
                .filter(r -> subscription == null || r.isSubscription() == subscription)
                .filter(r -> active == null || r.isActive() == active)
                .filter(r -> type == null || r.getType() == type)
                .map(RecurringTransactionResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public RecurringTransactionResponse findById(Long id) {
        return RecurringTransactionResponse.from(getEntity(id));
    }

    public RecurringTransactionResponse create(RecurringTransactionRequest request) {
        RecurringTransaction recurring = new RecurringTransaction();
        apply(recurring, request);
        recurringRepository.save(recurring);
        if (request.fromTransactionId() != null) {
            linkFirst(recurring, request.fromTransactionId());
        }
        reschedule(recurring);
        catchUpAndGenerateNow(recurring);
        return RecurringTransactionResponse.from(recurring);
    }

    /** Vincula un movimiento ya apuntado como la primera repeticion: no se vuelve a generar en su fecha. */
    private void linkFirst(RecurringTransaction recurring, Long transactionId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Movimiento", transactionId));
        if (transaction.getRecurringTransaction() != null) {
            throw new BusinessException("Ese movimiento ya pertenece a otro recurrente");
        }
        if (transaction.getType() != recurring.getType()) {
            throw new BusinessException("El movimiento y el recurrente deben ser del mismo tipo");
        }
        transaction.setRecurringTransaction(recurring);
        recurring.setLastGeneratedDate(transaction.getTransactionDate());
    }

    public RecurringTransactionResponse update(Long id, RecurringTransactionRequest request) {
        RecurringTransaction recurring = getEntity(id);
        boolean wasActive = recurring.isActive();
        boolean scheduleChanged = recurring.getFrequency() != request.frequency()
                || !recurring.getStartDate().equals(request.startDate())
                || !Objects.equals(recurring.getEndDate(), request.endDate());
        apply(recurring, request);
        if (scheduleChanged || (!wasActive && recurring.isActive())) {
            reschedule(recurring);
            catchUpAndGenerateNow(recurring);
        }
        return RecurringTransactionResponse.from(recurring);
    }

    public void delete(Long id) {
        recurringRepository.delete(getEntity(id));
    }

    /** Genera los movimientos vencidos hasta hoy, tambien los de dias en que la aplicacion no estuvo en marcha. */
    public List<TransactionResponse> generateDue() {
        LocalDate today = LocalDate.now();
        List<TransactionResponse> generated = new ArrayList<>();
        List<Account> touched = new ArrayList<>();
        // Primero, los que aun no han apuntado nada: recuperan lo de los ultimos dias (ej. creados ya pasada su fecha)
        for (RecurringTransaction r : recurringRepository.findNeverGeneratedForUpdate(today)) {
            catchUp(r, today, generated, touched);
        }
        for (RecurringTransaction r : recurringRepository.findDueForUpdate(today)) {
            generate(r, today, generated, touched);
        }
        balanceService.recalculate(touched.toArray(Account[]::new));
        return generated;
    }

    /**
     * Si al crearlo o cambiarle las fechas le toca hoy, se apunta ya: si no, no apareceria hasta la generacion de
     * la noche (y entretanto ni como movimiento ni como previsto).
     */
    private void catchUpAndGenerateNow(RecurringTransaction recurring) {
        if (!recurring.isActive()) {
            return;
        }
        LocalDate today = LocalDate.now();
        List<Account> touched = new ArrayList<>();
        List<TransactionResponse> generated = new ArrayList<>();
        catchUp(recurring, today, generated, touched);
        generate(recurring, today, generated, touched);
        balanceService.recalculate(touched.toArray(Account[]::new));
    }

    /**
     * Si aun no ha apuntado nada, apunta las repeticiones de los ultimos CATCH_UP_DAYS dias hasta hoy. Si una ya
     * estaba apuntada a mano (mismo tipo, importe y descripcion, en fechas cercanas), la vincula en vez de duplicarla.
     */
    private void catchUp(RecurringTransaction r, LocalDate today, List<TransactionResponse> generated, List<Account> touched) {
        if (r.getLastGeneratedDate() != null) {
            return;
        }
        LocalDate from = r.getStartDate().isAfter(today.minusDays(CATCH_UP_DAYS)) ? r.getStartDate() : today.minusDays(CATCH_UP_DAYS);
        LocalDate date = r.occurrenceOnOrAfter(from);
        while (date != null && !date.isAfter(today)) {
            Transaction existing = findManualRepetition(r, date);
            if (existing != null) {
                existing.setRecurringTransaction(r);
            } else {
                Transaction transaction = transactionRepository.save(toTransaction(r, date));
                touched.add(transaction.getAccount());
                generated.add(TransactionResponse.from(transaction, BigDecimal.ZERO));
            }
            r.setLastGeneratedDate(date);
            date = r.occurrenceOnOrAfter(date.plusDays(1));
        }
        r.setNextDate(date);
    }

    private Transaction findManualRepetition(RecurringTransaction r, LocalDate date) {
        String description = normalize(r.getDescription());
        return transactionRepository.findByTypeAndAmountAndTransactionDateBetweenAndRecurringTransactionIsNull(
                        r.getType(), r.getAmount(), date.minusDays(MATCH_DAYS), date.plusDays(MATCH_DAYS)).stream()
                .filter(t -> normalize(t.getDescription()).equals(description))
                .min(Comparator.comparing(t -> Math.abs(t.getTransactionDate().toEpochDay() - date.toEpochDay())))
                .orElse(null);
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").trim().toLowerCase(Locale.ROOT);
    }

    private void generate(RecurringTransaction r, LocalDate today, List<TransactionResponse> generated, List<Account> touched) {
        while (r.getNextDate() != null && !r.getNextDate().isAfter(today)) {
            LocalDate date = r.getNextDate();
            Transaction transaction = transactionRepository.save(toTransaction(r, date));
            touched.add(transaction.getAccount());
            generated.add(TransactionResponse.from(transaction, BigDecimal.ZERO));
            r.setLastGeneratedDate(date);
            r.setNextDate(r.occurrenceOnOrAfter(date.plusDays(1)));
        }
    }

    /** Cobros y pagos previstos desde hoy hasta dentro de N dias. */
    @Transactional(readOnly = true)
    public List<UpcomingTransactionResponse> upcoming(int days) {
        LocalDate limit = LocalDate.now().plusDays(days);
        List<UpcomingTransactionResponse> result = new ArrayList<>();
        for (RecurringTransaction r : recurringRepository.findByActiveTrueAndNextDateNotNull()) {
            LocalDate date = r.getNextDate();
            while (date != null && !date.isAfter(limit)) {
                result.add(UpcomingTransactionResponse.from(r, date));
                date = r.occurrenceOnOrAfter(date.plusDays(1));
            }
        }
        result.sort(Comparator.comparing(UpcomingTransactionResponse::date)
                .thenComparing(UpcomingTransactionResponse::description));
        return result;
    }

    /** Ingresos y gastos fijos vigentes, por moneda. */
    @Transactional(readOnly = true)
    public List<RecurringSummaryResponse> summary() {
        return recurringRepository.findByActiveTrueAndNextDateNotNull().stream()
                .collect(Collectors.groupingBy(RecurringTransaction::getCurrency, TreeMap::new, Collectors.toList()))
                .entrySet().stream()
                .map(e -> summarize(e.getKey(), e.getValue()))
                .toList();
    }

    private static RecurringSummaryResponse summarize(String currency, List<RecurringTransaction> items) {
        BigDecimal income = annualTotal(items, r -> r.getType() == TransactionType.INCOME);
        BigDecimal expenses = annualTotal(items, r -> r.getType() == TransactionType.EXPENSE);
        BigDecimal subscriptions = annualTotal(items, RecurringTransaction::isSubscription);
        return new RecurringSummaryResponse(currency, perMonth(income), perMonth(expenses),
                perMonth(income.subtract(expenses)),
                items.stream().filter(RecurringTransaction::isSubscription).count(),
                perMonth(subscriptions), subscriptions);
    }

    private static BigDecimal annualTotal(List<RecurringTransaction> items, Predicate<RecurringTransaction> filter) {
        return items.stream().filter(filter)
                .map(r -> r.getAmount().multiply(r.getFrequency().timesPerYear()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal perMonth(BigDecimal annual) {
        return annual.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
    }

    /** Situa la proxima fecha en hoy o despues: no se generan movimientos de fechas pasadas ni ya generadas. */
    private static void reschedule(RecurringTransaction recurring) {
        LocalDate from = LocalDate.now();
        LocalDate last = recurring.getLastGeneratedDate();
        if (last != null && !last.isBefore(from)) {
            from = last.plusDays(1);
        }
        recurring.setNextDate(recurring.occurrenceOnOrAfter(from));
    }

    private static Transaction toTransaction(RecurringTransaction r, LocalDate date) {
        Transaction t = new Transaction();
        t.setType(r.getType());
        t.setAmount(r.getAmount());
        t.setCurrency(r.getCurrency());
        t.setTransactionDate(date);
        t.setDescription(r.getDescription());
        t.setCategory(r.getCategory());
        t.setAccount(r.getAccount());
        t.setRecurringTransaction(r);
        return t;
    }

    private RecurringTransaction getEntity(Long id) {
        return recurringRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movimiento recurrente", id));
    }

    private void apply(RecurringTransaction recurring, RecurringTransactionRequest request) {
        boolean subscription = request.subscription() != null ? request.subscription() : recurring.isSubscription();
        if (subscription && request.type() != TransactionType.EXPENSE) {
            throw new BusinessException("Una suscripcion debe ser un gasto (EXPENSE)");
        }
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new BusinessException("endDate no puede ser anterior a startDate");
        }
        Category category = null;
        if (request.categoryId() != null) {
            category = categoryService.getEntity(request.categoryId());
            if (category.getType() != request.type()) {
                throw new BusinessException("La categoria " + category.getName() + " es de tipo "
                        + category.getType() + " y el movimiento es de tipo " + request.type());
            }
        }
        recurring.setType(request.type());
        recurring.setAmount(request.amount());
        if (request.currency() != null) {
            recurring.setCurrency(request.currency());
        }
        recurring.setDescription(request.description().trim());
        recurring.setFrequency(request.frequency());
        recurring.setStartDate(request.startDate());
        recurring.setEndDate(request.endDate());
        recurring.setSubscription(subscription);
        if (request.active() != null) {
            recurring.setActive(request.active());
        }
        recurring.setCategory(category);
        recurring.setAccount(request.accountId() != null ? accountService.getEntity(request.accountId()) : null);
        recurring.setNotes(request.notes());
    }
}
