package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.Budget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BudgetRepository extends JpaRepository<Budget, Long> {

    List<Budget> findByYearAndMonth(int year, int month);

    List<Budget> findAllByOrderByYearDescMonthDesc();

    boolean existsByCategoryIdAndYearAndMonth(Long categoryId, int year, int month);

    boolean existsByCategoryIdAndYearAndMonthAndIdNot(Long categoryId, int year, int month, Long id);
}
