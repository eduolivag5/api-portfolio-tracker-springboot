package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.RecurringInvestment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface RecurringInvestmentRepository extends JpaRepository<RecurringInvestment, Long> {

    List<RecurringInvestment> findAllByOrderByNextDateAscIdAsc();

    List<RecurringInvestment> findByActiveTrueAndNextDateLessThanEqual(LocalDate date);
}
