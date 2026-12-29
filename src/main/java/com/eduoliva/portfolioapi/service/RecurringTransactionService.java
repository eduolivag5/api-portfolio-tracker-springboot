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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class RecurringTransactionService {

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
        for (RecurringTransaction r : recurringRepository.findDueForUpdate(today)) {
            while (r.getNextDate() != null && !r.getNextDate().isAfter(today)) {
                LocalDate date = r.getNextDate();
                Transaction transaction = transactionRepository.save(toTransaction(r, date));
                touched.add(transaction.getAccount());
                generated.add(TransactionResponse.from(transaction, BigDecimal.ZERO));
                r.setLastGeneratedDate(date);
                r.setNextDate(r.occurrenceOnOrAfter(date.plusDays(1)));
            }
        }
        balanceService.recalculate(touched.toArray(Account[]::new));
        return generated;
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
