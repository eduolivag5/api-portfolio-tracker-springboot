package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.RecurringTransaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface RecurringTransactionRepository extends JpaRepository<RecurringTransaction, Long> {

    List<RecurringTransaction> findAllByOrderByDescriptionAsc();

    List<RecurringTransaction> findByActiveTrueAndNextDateNotNull();

    /** Con bloqueo, para que dos ejecuciones a la vez no dupliquen movimientos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RecurringTransaction r where r.active = true and r.nextDate <= :date order by r.id")
    List<RecurringTransaction> findDueForUpdate(@Param("date") LocalDate date);

    /** Los que aun no han apuntado nada y ya han empezado (con bloqueo, como findDueForUpdate). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select r from RecurringTransaction r
            where r.active = true and r.lastGeneratedDate is null and r.startDate <= :date order by r.id
            """)
    List<RecurringTransaction> findNeverGeneratedForUpdate(@Param("date") LocalDate date);
}
