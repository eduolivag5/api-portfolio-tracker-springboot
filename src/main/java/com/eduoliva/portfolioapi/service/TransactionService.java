package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CategoryTotalResponse;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.dto.TransactionResponse;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final CategoryService categoryService;
    private final AccountService accountService;
    private final TransactionTotals totals;
    private final AccountBalanceService balanceService;

    @Transactional(readOnly = true)
    public List<TransactionResponse> search(LocalDate from, LocalDate to, TransactionType type,
                                            Long categoryId, Long accountId, PaymentMethod paymentMethod) {
        return search(from, to, type, categoryId, accountId, paymentMethod, null);
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> search(LocalDate from, LocalDate to, TransactionType type,
                                            Long categoryId, Long accountId, PaymentMethod paymentMethod, Long groupId) {
        Specification<Transaction> spec = (root, query, cb) -> cb.conjunction();
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("transactionDate"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("transactionDate"), to));
        }
        if (type != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), type));
        }
        if (categoryId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("category").get("id"), categoryId));
        }
        if (accountId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("account").get("id"), accountId));
        }
        if (paymentMethod != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("paymentMethod"), paymentMethod));
        }
        if (groupId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("transactionGroup").get("id"), groupId));
        }
        Sort sort = Sort.by(Sort.Order.desc("transactionDate"), Sort.Order.desc("id"));
        Map<Long, BigDecimal> reimbursed = transactionRepository.reimbursedAmounts().stream()
                .collect(Collectors.toMap(TransactionRepository.ReimbursedTotal::getExpenseId,
                        TransactionRepository.ReimbursedTotal::getTotal));
        return transactionRepository.findAll(spec, sort).stream()
                .map(t -> TransactionResponse.from(t, reimbursed.getOrDefault(t.getId(), BigDecimal.ZERO)))
                .toList();
    }

    @Transactional(readOnly = true)
    public TransactionResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    @Transactional(readOnly = true)
    public List<CategoryTotalResponse> totalsByCategory(TransactionType type, LocalDate from, LocalDate to) {
        return totals.byCategory(type, from, to);
    }

    // ---------- Devoluciones (bizums de otras personas por su parte de un gasto) ----------

    @Transactional(readOnly = true)
    public List<TransactionResponse> reimbursements(Long expenseId) {
        getEntity(expenseId);
        return transactionRepository.findByReimbursedTransactionIdOrderByTransactionDateAscIdAsc(expenseId).stream()
                .map(t -> TransactionResponse.from(t, BigDecimal.ZERO))
                .toList();
    }

    /** Vincula un ingreso ya registrado a un gasto. Devuelve el gasto. */
    public TransactionResponse linkReimbursement(Long expenseId, Long incomeId) {
        Transaction expense = getEntity(expenseId);
        Transaction income = getEntity(incomeId);
        income.setReimbursedTransaction(expense);
        validateReimbursements(income);
        return toResponse(expense);
    }

    /** El ingreso no se borra: vuelve a contar como ingreso. */
    public void unlinkReimbursement(Long expenseId, Long incomeId) {
        Transaction income = getEntity(incomeId);
        if (income.getReimbursedTransaction() == null || !income.getReimbursedTransaction().getId().equals(expenseId)) {
            throw new BusinessException("El movimiento " + incomeId + " no esta vinculado al gasto " + expenseId);
        }
        income.setReimbursedTransaction(null);
    }

    /** Comprueba el movimiento como devolucion y como gasto devuelto. Si algo no cuadra, se deshace el cambio. */
    private void validateReimbursements(Transaction transaction) {
        Transaction expense = transaction.getReimbursedTransaction();
        if (expense != null) {
            if (transaction.getType() != TransactionType.INCOME || expense.getType() != TransactionType.EXPENSE) {
                throw new BusinessException("Solo se puede vincular un ingreso (INCOME) a un gasto (EXPENSE)");
            }
            if (!transaction.getCurrency().equals(expense.getCurrency())) {
                throw new BusinessException("La devolucion debe estar en la misma moneda que el gasto ("
                        + expense.getCurrency() + ")");
            }
            checkNotOverReimbursed(expense);
        }
        List<Transaction> received =
                transactionRepository.findByReimbursedTransactionIdOrderByTransactionDateAscIdAsc(transaction.getId());
        if (!received.isEmpty()) {
            if (transaction.getType() != TransactionType.EXPENSE
                    || received.stream().anyMatch(r -> !r.getCurrency().equals(transaction.getCurrency()))) {
                throw new BusinessException("No se puede cambiar el tipo ni la moneda de un gasto con devoluciones");
            }
            checkNotOverReimbursed(transaction);
        }
    }

    private void checkNotOverReimbursed(Transaction expense) {
        BigDecimal reimbursed = transactionRepository.reimbursedAmount(expense.getId());
        if (reimbursed.compareTo(expense.getAmount()) > 0) {
            throw new BusinessException("Las devoluciones (" + reimbursed + ") superan el importe del gasto ("
                    + expense.getAmount() + ")");
        }
    }

    private TransactionResponse toResponse(Transaction transaction) {
        return TransactionResponse.from(transaction, transactionRepository.reimbursedAmount(transaction.getId()));
    }

    public TransactionResponse create(TransactionRequest request) {
        Transaction transaction = new Transaction();
        apply(transaction, request);
        transactionRepository.save(transaction);
        validateReimbursements(transaction);
        balanceService.recalculate(transaction.getAccount());
        return toResponse(transaction);
    }

    public TransactionResponse update(Long id, TransactionRequest request) {
        Transaction transaction = getEntity(id);
        var previousAccount = transaction.getAccount();
        apply(transaction, request);
        validateReimbursements(transaction);
        balanceService.recalculate(previousAccount, transaction.getAccount());
        return toResponse(transaction);
    }

    public void delete(Long id) {
        Transaction transaction = getEntity(id);
        transactionRepository.delete(transaction);
        balanceService.recalculate(transaction.getAccount());
    }

    private Transaction getEntity(Long id) {
        return transactionRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Movimiento", id));
    }

    private void apply(Transaction transaction, TransactionRequest request) {
        Category category = null;
        if (request.categoryId() != null) {
            category = categoryService.getEntity(request.categoryId());
            if (category.getType() != request.type()) {
                throw new BusinessException("La categoria " + category.getName() + " es de tipo "
                        + category.getType() + " y el movimiento es de tipo " + request.type());
            }
        }
        transaction.setType(request.type());
        transaction.setAmount(request.amount());
        if (request.currency() != null) {
            transaction.setCurrency(request.currency());
        }
        transaction.setTransactionDate(request.transactionDate());
        transaction.setDescription(request.description().trim());
        transaction.setCategory(category);
        transaction.setAccount(request.accountId() != null ? accountService.getEntity(request.accountId()) : null);
        transaction.setPaymentMethod(request.paymentMethod());
        transaction.setCounterparty(request.counterparty());
        transaction.setReimbursedTransaction(request.reimbursedTransactionId() != null
                ? getEntity(request.reimbursedTransactionId()) : null);
        transaction.setNotes(request.notes());
    }
}
