package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.VacationPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VacationPlanRepository extends JpaRepository<VacationPlan, Long> {

    Optional<VacationPlan> findByYear(int year);
}
