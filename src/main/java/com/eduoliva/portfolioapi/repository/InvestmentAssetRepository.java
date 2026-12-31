package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.InvestmentAsset;
import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvestmentAssetRepository extends JpaRepository<InvestmentAsset, Long> {

    List<InvestmentAsset> findAllByOrderBySymbolAsc();

    List<InvestmentAsset> findByTypeOrderBySymbolAsc(InvestmentAssetType type);

    boolean existsBySymbolIgnoreCase(String symbol);

    java.util.Optional<InvestmentAsset> findBySymbolIgnoreCase(String symbol);

    List<InvestmentAsset> findByPriceSymbolNotNull();

    boolean existsBySymbolIgnoreCaseAndIdNot(String symbol, Long id);
}
