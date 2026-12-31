package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.TransactionGroupRequest;
import com.eduoliva.portfolioapi.dto.TransactionGroupResponse;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.TransactionGroup;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.TransactionGroupRepository;
import com.eduoliva.portfolioapi.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Grupos de movimientos elegidos a mano ("Viaje Alemania") y lo que suman. */
@Service
@RequiredArgsConstructor
@Transactional
public class TransactionGroupService {

    private final TransactionGroupRepository groupRepository;
    private final TransactionRepository transactionRepository;

    /** Todos los grupos con sus totales: los que tienen movimientos mas recientes, primero. */
    @Transactional(readOnly = true)
    public List<TransactionGroupResponse> findAll() {
        Map<Long, List<Transaction>> byGroup = transactionRepository.findByTransactionGroupIsNotNull().stream()
                .collect(Collectors.groupingBy(t -> t.getTransactionGroup().getId()));
        Map<Long, BigDecimal> reimbursed = reimbursedAmounts();
        return groupRepository.findAllByOrderByNameAsc().stream()
                .map(g -> toResponse(g, byGroup.getOrDefault(g.getId(), List.of()), reimbursed))
                .sorted((a, b) -> {
                    // Sin movimientos, al final; si no, del ultimo movimiento mas reciente al mas antiguo
                    if (a.lastDate() == null || b.lastDate() == null) {
                        return a.lastDate() == null ? (b.lastDate() == null ? 0 : 1) : -1;
                    }
                    return b.lastDate().compareTo(a.lastDate());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public TransactionGroupResponse findById(Long id) {
        TransactionGroup group = getEntity(id);
        return toResponse(group, transactionRepository.findByTransactionGroupId(id), reimbursedAmounts());
    }

    public TransactionGroupResponse create(TransactionGroupRequest request) {
        String name = request.name().trim();
        if (groupRepository.existsByNameIgnoreCase(name)) {
            throw new BusinessException("Ya existe un grupo llamado \"" + name + "\"");
        }
        TransactionGroup group = new TransactionGroup();
        group.setName(name);
        groupRepository.save(group);
        return toResponse(group, List.of(), Map.of());
    }

    public TransactionGroupResponse rename(Long id, TransactionGroupRequest request) {
        TransactionGroup group = getEntity(id);
        String name = request.name().trim();
        if (groupRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new BusinessException("Ya existe un grupo llamado \"" + name + "\"");
        }
        group.setName(name);
        return findById(id);
    }

    /** Borra el grupo; sus movimientos no se borran, solo dejan de estar agrupados. */
    public void delete(Long id) {
        TransactionGroup group = getEntity(id);
        transactionRepository.findByTransactionGroupId(id).forEach(t -> t.setTransactionGroup(null));
        groupRepository.delete(group);
    }

    /** Mete los movimientos en el grupo (si estaban en otro, se cambian a este). */
    public TransactionGroupResponse addTransactions(Long id, Collection<Long> transactionIds) {
        TransactionGroup group = getEntity(id);
        loadTransactions(transactionIds).forEach(t -> t.setTransactionGroup(group));
        transactionRepository.flush();
        return findById(id);
    }

    /** Saca los movimientos de su grupo, sea cual sea. */
    public void removeTransactions(Collection<Long> transactionIds) {
        loadTransactions(transactionIds).forEach(t -> t.setTransactionGroup(null));
    }

    private List<Transaction> loadTransactions(Collection<Long> ids) {
        LinkedHashSet<Long> unique = new LinkedHashSet<>(ids);
        List<Transaction> found = transactionRepository.findAllById(unique);
        if (found.size() != unique.size()) {
            Long missing = unique.stream()
                    .filter(id -> found.stream().noneMatch(t -> t.getId().equals(id)))
                    .findFirst().orElse(null);
            throw new ResourceNotFoundException("Movimiento", missing);
        }
        return found;
    }

    private TransactionGroup getEntity(Long id) {
        return groupRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Grupo", id));
    }

    private Map<Long, BigDecimal> reimbursedAmounts() {
        return transactionRepository.reimbursedAmounts().stream()
                .collect(Collectors.toMap(TransactionRepository.ReimbursedTotal::getExpenseId,
                        TransactionRepository.ReimbursedTotal::getTotal));
    }

    /**
     * Totales como en el resto de la app: un gasto cuenta lo que queda tras sus devoluciones y una devolucion no es
     * un ingreso (ya resta en su gasto), asi que tampoco cuenta como movimiento del grupo.
     */
    private static TransactionGroupResponse toResponse(TransactionGroup group, List<Transaction> transactions,
                                                       Map<Long, BigDecimal> reimbursed) {
        List<Transaction> counted = transactions.stream().filter(t -> t.getReimbursedTransaction() == null).toList();
        BigDecimal expense = counted.stream()
                .filter(t -> t.getType() == TransactionType.EXPENSE)
                .map(t -> t.getAmount().subtract(reimbursed.getOrDefault(t.getId(), BigDecimal.ZERO)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal income = counted.stream()
                .filter(t -> t.getType() == TransactionType.INCOME)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDate first = counted.stream().map(Transaction::getTransactionDate).filter(Objects::nonNull).min(LocalDate::compareTo).orElse(null);
        LocalDate last = counted.stream().map(Transaction::getTransactionDate).filter(Objects::nonNull).max(LocalDate::compareTo).orElse(null);
        return new TransactionGroupResponse(group.getId(), group.getName(), counted.size(), expense, income,
                income.subtract(expense), first, last);
    }
}
