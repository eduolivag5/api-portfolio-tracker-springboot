package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.InvestmentTransactionRequest;
import com.eduoliva.portfolioapi.dto.InvestmentTransactionResponse;
import com.eduoliva.portfolioapi.entity.InvestmentTransaction;
import com.eduoliva.portfolioapi.entity.enums.InvestmentTransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.InvestmentTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Tras cada cambio se recalcula la posicion: si queda en negativo, se lanza un error y se deshace el cambio. */
@Service
@RequiredArgsConstructor
@Transactional
public class InvestmentTransactionService {

    private final InvestmentTransactionRepository transactionRepository;
    private final InvestmentAssetService assetService;
    private final AccountService accountService;

    @Transactional(readOnly = true)
    public List<InvestmentTransactionResponse> findAll(Long assetId) {
        List<InvestmentTransaction> txs = assetId != null
                ? transactionRepository.findByAssetIdOrderByTransactionDateDescIdDesc(assetId)
                : transactionRepository.findAllByOrderByTransactionDateDescIdDesc();
        return txs.stream().map(InvestmentTransactionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public InvestmentTransactionResponse findById(Long id) {
        return InvestmentTransactionResponse.from(getEntity(id));
    }

    public InvestmentTransactionResponse create(InvestmentTransactionRequest request) {
        InvestmentTransaction tx = new InvestmentTransaction();
        apply(tx, request);
        transactionRepository.save(tx);
        assetService.holding(request.assetId());
        return InvestmentTransactionResponse.from(tx);
    }

    public InvestmentTransactionResponse update(Long id, InvestmentTransactionRequest request) {
        InvestmentTransaction tx = getEntity(id);
        Long previousAssetId = tx.getAsset().getId();
        apply(tx, request);
        assetService.holding(request.assetId());
        if (!previousAssetId.equals(request.assetId())) {
            assetService.holding(previousAssetId);
        }
        return InvestmentTransactionResponse.from(tx);
    }

    public void delete(Long id) {
        InvestmentTransaction tx = getEntity(id);
        Long assetId = tx.getAsset().getId();
        transactionRepository.delete(tx);
        assetService.holding(assetId);
    }

    private InvestmentTransaction getEntity(Long id) {
        return transactionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Operacion de inversion", id));
    }

    private void apply(InvestmentTransaction tx, InvestmentTransactionRequest request) {
        InvestmentTransactionType type = request.type();
        boolean trade = type == InvestmentTransactionType.BUY || type == InvestmentTransactionType.SELL;
        boolean dividend = type == InvestmentTransactionType.DIVIDEND;
        if (!dividend && request.quantity() == null) {
            throw new BusinessException("quantity es obligatorio en operaciones " + type);
        }
        if (trade && request.pricePerUnit() == null) {
            throw new BusinessException("pricePerUnit es obligatorio en compras y ventas");
        }
        if (dividend && request.grossAmount() == null) {
            throw new BusinessException("grossAmount es obligatorio en dividendos");
        }
        tx.setAsset(assetService.getEntity(request.assetId()));
        tx.setType(type);
        tx.setQuantity(dividend ? null : request.quantity());
        tx.setPricePerUnit(trade ? request.pricePerUnit() : null);
        tx.setGrossAmount(dividend ? request.grossAmount() : null);
        tx.setFee(request.fee());
        tx.setTax(request.tax());
        tx.setTransactionDate(request.transactionDate());
        tx.setAccount(request.accountId() != null ? accountService.getEntity(request.accountId()) : null);
        tx.setNotes(request.notes());
    }
}
