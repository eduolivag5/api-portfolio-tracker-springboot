package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.CryptoAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CryptoAssetRepository extends JpaRepository<CryptoAsset, Long> {

    List<CryptoAsset> findAllByOrderBySymbolAsc();

    Optional<CryptoAsset> findBySymbolIgnoreCase(String symbol);

    boolean existsBySymbolIgnoreCase(String symbol);

    boolean existsBySymbolIgnoreCaseAndIdNot(String symbol, Long id);
}
