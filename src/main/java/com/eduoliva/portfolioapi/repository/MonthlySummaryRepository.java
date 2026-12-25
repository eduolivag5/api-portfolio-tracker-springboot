package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.MonthlySummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MonthlySummaryRepository extends JpaRepository<MonthlySummary, Long> {

    Optional<MonthlySummary> findByYearAndMonth(int year, int month);

    /** Periodos codificados como yyyyMM (ej. 202611). */
    @Query("""
            select m from MonthlySummary m
            where (m.year * 100 + m.month) between :fromPeriod and :toPeriod
            order by m.year asc, m.month asc
            """)
    List<MonthlySummary> findBetweenPeriods(@Param("fromPeriod") int fromPeriod, @Param("toPeriod") int toPeriod);
}
