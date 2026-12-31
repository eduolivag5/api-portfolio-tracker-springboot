package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.TransactionGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransactionGroupRepository extends JpaRepository<TransactionGroup, Long> {

    List<TransactionGroup> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
