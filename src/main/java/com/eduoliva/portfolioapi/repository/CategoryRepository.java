package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findAllByOrderByTypeAscNameAsc();

    List<Category> findByTypeOrderByNameAsc(TransactionType type);

    boolean existsByNameIgnoreCaseAndType(String name, TransactionType type);

    boolean existsByNameIgnoreCaseAndTypeAndIdNot(String name, TransactionType type, Long id);
}
