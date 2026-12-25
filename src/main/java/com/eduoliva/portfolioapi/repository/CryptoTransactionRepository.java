package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.CryptoTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CryptoTransactionRepository extends JpaRepository<CryptoTransaction, Long> {

    List<CryptoTransaction> findAllByOrderByTransactionDateDesc();

    List<CryptoTransaction> findByAssetIdOrderByTransactionDateDesc(Long assetId);

    List<CryptoTransaction> findByAssetIdOrderByTransactionDateAsc(Long assetId);
}
