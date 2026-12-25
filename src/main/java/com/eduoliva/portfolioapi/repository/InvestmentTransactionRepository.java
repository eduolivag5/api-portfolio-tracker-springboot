package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.InvestmentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvestmentTransactionRepository extends JpaRepository<InvestmentTransaction, Long> {

    List<InvestmentTransaction> findAllByOrderByTransactionDateDescIdDesc();

    List<InvestmentTransaction> findByAssetIdOrderByTransactionDateDescIdDesc(Long assetId);

    /** En orden cronologico, para calcular posiciones. */
    List<InvestmentTransaction> findAllByOrderByTransactionDateAscIdAsc();

    List<InvestmentTransaction> findByAssetIdOrderByTransactionDateAscIdAsc(Long assetId);

    boolean existsByAssetId(Long assetId);
}
