package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CryptoTransactionRequest;
import com.eduoliva.portfolioapi.dto.CryptoTransactionResponse;
import com.eduoliva.portfolioapi.entity.CryptoTransaction;
import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.CryptoTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional
public class CryptoTransactionService {

    private final CryptoTransactionRepository transactionRepository;
    private final CryptoAssetService assetService;
    private final ExchangeRateUpdater rateUpdater;

    @Transactional(readOnly = true)
    public List<CryptoTransactionResponse> findAll(Long assetId) {
        List<CryptoTransaction> txs = assetId != null
                ? transactionRepository.findByAssetIdOrderByTransactionDateDesc(assetId)
                : transactionRepository.findAllByOrderByTransactionDateDesc();
        return txs.stream().map(CryptoTransactionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public CryptoTransactionResponse findById(Long id) {
        return CryptoTransactionResponse.from(getEntity(id));
    }

    public CryptoTransactionResponse create(CryptoTransactionRequest request) {
        CryptoTransaction tx = new CryptoTransaction();
        apply(tx, request);
        checkQuantities(tx.getAsset().getId(), null, tx);
        return CryptoTransactionResponse.from(transactionRepository.save(tx));
    }

    public CryptoTransactionResponse update(Long id, CryptoTransactionRequest request) {
        CryptoTransaction tx = getEntity(id);
        // Se valida con una copia antes de tocar la operacion guardada
        CryptoTransaction candidate = new CryptoTransaction();
        apply(candidate, request);
        checkQuantities(candidate.getAsset().getId(), id, candidate);
        if (!tx.getAsset().getId().equals(candidate.getAsset().getId())) {
            checkQuantities(tx.getAsset().getId(), id, null);
        }
        apply(tx, request);
        return CryptoTransactionResponse.from(tx);
    }

    /** Falla si, sin esta operacion, alguna venta o salida posterior se queda sin saldo. */
    public void delete(Long id) {
        CryptoTransaction tx = getEntity(id);
        checkQuantities(tx.getAsset().getId(), id, null);
        transactionRepository.delete(tx);
    }

    /** Operaciones de la cripto sin la {@code excluded} y con la {@code added}: nunca se saca mas de lo que hay. */
    private void checkQuantities(Long assetId, Long excluded, CryptoTransaction added) {
        List<CryptoTransaction> txs = new ArrayList<>(transactionRepository.findByAssetIdOrderByTransactionDateAsc(assetId).stream()
                .filter(t -> !t.getId().equals(excluded))
                .toList());
        if (added != null) {
            txs.add(added);
        }
        assetService.checkQuantities(assetService.getEntity(assetId), txs);
    }

    private CryptoTransaction getEntity(Long id) {
        return transactionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Transaccion cripto", id));
    }

    private void apply(CryptoTransaction tx, CryptoTransactionRequest request) {
        boolean needsPrice = request.type() == CryptoTransactionType.BUY || request.type() == CryptoTransactionType.SELL;
        if (needsPrice && request.pricePerUnit() == null) {
            throw new BusinessException("pricePerUnit es obligatorio en compras y ventas");
        }
        if (request.fee() != null && request.feeCurrency() == null) {
            throw new BusinessException("feeCurrency es obligatorio si se indica fee");
        }
        tx.setAsset(assetService.getEntity(request.assetId()));
        tx.setType(request.type());
        tx.setQuantity(request.quantity());
        tx.setPricePerUnit(request.pricePerUnit());
        if (request.fiatCurrency() != null) {
            tx.setFiatCurrency(request.fiatCurrency());
        }
        tx.setFee(request.fee());
        tx.setFeeCurrency(request.feeCurrency() != null ? request.feeCurrency().toUpperCase(Locale.ROOT) : null);
        tx.setTransactionDate(request.transactionDate());
        tx.setPlatform(request.platform());
        tx.setTxHash(request.txHash());
        tx.setNotes(request.notes());
        // Para pasar el importe a la moneda base y a la del precio (USD) hacen falta los tipos de cambio de ese dia
        rateUpdater.ensure(tx.getFiatCurrency(), tx.getTransactionDate().toLocalDate());
        rateUpdater.ensure(tx.getAsset().getPriceCurrency(), tx.getTransactionDate().toLocalDate());
    }
}
