package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.BudgetRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BudgetRuleRepository extends JpaRepository<BudgetRule, Long> {

    List<BudgetRule> findAllByOrderByStartMonthAsc();
}
