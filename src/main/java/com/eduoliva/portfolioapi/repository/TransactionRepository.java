package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    /** Sumas brutas, sin las devoluciones (que no son ingresos). */
    @Query("""
            select new com.eduoliva.portfolioapi.repository.AmountRow(
                c.id, c.name, t.currency, t.transactionDate, sum(t.amount))
            from Transaction t left join t.category c
            where t.type = :type and t.reimbursedTransaction is null and t.transactionDate between :from and :to
            group by c.id, c.name, t.currency, t.transactionDate
            """)
    List<AmountRow> sumAmounts(@Param("type") TransactionType type,
                               @Param("from") LocalDate from,
                               @Param("to") LocalDate to);

    /** Devoluciones de los gastos del periodo, con la categoria y la fecha del gasto. */
    @Query("""
            select new com.eduoliva.portfolioapi.repository.AmountRow(
                c.id, c.name, e.currency, e.transactionDate, sum(r.amount))
            from Transaction r join r.reimbursedTransaction e left join e.category c
            where e.transactionDate between :from and :to
            group by c.id, c.name, e.currency, e.transactionDate
            """)
    List<AmountRow> sumReimbursements(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select coalesce(sum(r.amount), 0) from Transaction r where r.reimbursedTransaction.id = :expenseId")
    BigDecimal reimbursedAmount(@Param("expenseId") Long expenseId);

    interface ReimbursedTotal {
        Long getExpenseId();

        BigDecimal getTotal();
    }

    @Query("""
            select r.reimbursedTransaction.id as expenseId, sum(r.amount) as total
            from Transaction r where r.reimbursedTransaction is not null
            group by r.reimbursedTransaction.id
            """)
    List<ReimbursedTotal> reimbursedAmounts();

    List<Transaction> findByReimbursedTransactionIdOrderByTransactionDateAscIdAsc(Long expenseId);

    /** Posibles duplicados de un pago de Cartera: mismo dia, tipo e importe. */
    List<Transaction> findByTransactionDateAndTypeAndAmount(LocalDate date, TransactionType type, BigDecimal amount);

    /** Ultimos movimientos de un tipo con categoria, del mas reciente al mas antiguo (para deducir la categoria de un comercio). */
    List<Transaction> findTop300ByTypeAndCategoryIsNotNullOrderByTransactionDateDescIdDesc(TransactionType type);

    /** Movimientos de una cuenta posteriores a un saldo anotado: de dias siguientes, o del mismo dia pero creados despues. */
    @Query("""
            select t from Transaction t
            where t.account.id = :accountId
              and (t.transactionDate > :date or (t.transactionDate = :date and t.createdAt >= :since))
            """)
    List<Transaction> findAfterBalance(@Param("accountId") Long accountId,
                                       @Param("date") LocalDate date,
                                       @Param("since") Instant since);
}
