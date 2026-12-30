package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AccountBalanceSnapshotRepository extends JpaRepository<AccountBalanceSnapshot, Long> {

    List<AccountBalanceSnapshot> findByAccountIdOrderBySnapshotDateAsc(Long accountId);

    List<AccountBalanceSnapshot> findByAccountIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
            Long accountId, LocalDate from, LocalDate to);

    Optional<AccountBalanceSnapshot> findByAccountIdAndSnapshotDate(Long accountId, LocalDate date);

    /** Todos los saldos registrados, de todas las cuentas, del mas antiguo al mas reciente (evolucion del patrimonio). */
    List<AccountBalanceSnapshot> findAllByOrderBySnapshotDateAsc();

    /** Ultimo saldo conocido de la cuenta en o antes de una fecha. */
    Optional<AccountBalanceSnapshot> findFirstByAccountIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
            Long accountId, LocalDate date);
}
