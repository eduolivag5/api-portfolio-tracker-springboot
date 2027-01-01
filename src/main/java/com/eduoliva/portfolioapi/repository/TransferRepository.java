package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface TransferRepository extends JpaRepository<Transfer, Long>, JpaSpecificationExecutor<Transfer> {

    /** Traspasos que entran o salen de una cuenta posteriores a un saldo anotado (mismo criterio que los movimientos). */
    @Query("""
            select t from Transfer t
            where (t.fromAccount.id = :accountId or t.toAccount.id = :accountId)
              and (t.transferDate > :date or (t.transferDate = :date and t.createdAt >= :since))
            """)
    List<Transfer> findAfterBalance(@Param("accountId") Long accountId,
                                    @Param("date") LocalDate date,
                                    @Param("since") Instant since);

    /** Traspasos generados por un traspaso fijo entre dos fechas. */
    List<Transfer> findByRecurringTransferIsNotNullAndTransferDateBetween(LocalDate from, LocalDate to);
}
