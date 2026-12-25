package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.ExchangeRate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExchangeRateRepository extends JpaRepository<ExchangeRate, Long> {

    List<ExchangeRate> findByCurrencyOrderByRateDateAsc(String currency);

    Optional<ExchangeRate> findByCurrencyAndRateDate(String currency, LocalDate rateDate);

    /** Ultimo tipo registrado de cada divisa. */
    @Query("""
            select e from ExchangeRate e
            where e.rateDate = (select max(x.rateDate) from ExchangeRate x where x.currency = e.currency)
            order by e.currency
            """)
    List<ExchangeRate> findLatest();
}
