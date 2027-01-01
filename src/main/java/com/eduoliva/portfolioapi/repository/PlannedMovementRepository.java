package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.PlannedMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlannedMovementRepository extends JpaRepository<PlannedMovement, Long> {

    List<PlannedMovement> findAllByOrderByStartMonthAscNameAsc();
}
