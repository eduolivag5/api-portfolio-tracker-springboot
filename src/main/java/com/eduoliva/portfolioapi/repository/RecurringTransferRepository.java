package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.RecurringTransfer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface RecurringTransferRepository extends JpaRepository<RecurringTransfer, Long> {

    List<RecurringTransfer> findAllByOrderByIdAsc();

    List<RecurringTransfer> findByActiveTrueAndNextDateNotNull();

    /** Con bloqueo, para que dos ejecuciones a la vez no dupliquen traspasos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RecurringTransfer r where r.active = true and r.nextDate <= :date order by r.id")
    List<RecurringTransfer> findDueForUpdate(@Param("date") LocalDate date);
}
