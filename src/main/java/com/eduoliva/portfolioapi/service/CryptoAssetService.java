package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CryptoAssetRequest;
import com.eduoliva.portfolioapi.dto.CryptoAssetResponse;
import com.eduoliva.portfolioapi.dto.CryptoHoldingResponse;
import com.eduoliva.portfolioapi.entity.CryptoAsset;
import com.eduoliva.portfolioapi.entity.CryptoTransaction;
import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.CryptoAssetRepository;
import com.eduoliva.portfolioapi.repository.CryptoTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class CryptoAssetService {

    private final CryptoAssetRepository assetRepository;
    private final CryptoTransactionRepository transactionRepository;
    private final ExchangeRateService exchangeRateService;

    @Transactional(readOnly = true)
    public List<CryptoAssetResponse> findAll() {
        return assetRepository.findAllByOrderBySymbolAsc().stream().map(CryptoAssetResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public CryptoAssetResponse findById(Long id) {
        return CryptoAssetResponse.from(getEntity(id));
    }

    public CryptoAssetResponse create(CryptoAssetRequest request) {
        if (assetRepository.existsBySymbolIgnoreCase(request.symbol())) {
            throw new BusinessException("Ya existe la cripto " + request.symbol());
        }
        CryptoAsset asset = new CryptoAsset();
        apply(asset, request);
        return CryptoAssetResponse.from(assetRepository.save(asset));
    }

    public CryptoAssetResponse update(Long id, CryptoAssetRequest request) {
        CryptoAsset asset = getEntity(id);
        if (assetRepository.existsBySymbolIgnoreCaseAndIdNot(request.symbol(), id)) {
            throw new BusinessException("Ya existe la cripto " + request.symbol());
        }
        apply(asset, request);
        return CryptoAssetResponse.from(asset);
    }

    public CryptoAssetResponse updatePrice(Long id, BigDecimal price) {
        CryptoAsset asset = getEntity(id);
        asset.setCurrentPrice(price);
        asset.setPriceUpdatedAt(Instant.now());
        return CryptoAssetResponse.from(asset);
    }

    public void delete(Long id) {
        assetRepository.delete(getEntity(id));
    }

    // ---------- Posiciones (holdings) ----------

    @Transactional(readOnly = true)
    public List<CryptoHoldingResponse> holdings() {
        Map<Long, List<CryptoTransaction>> byAsset = transactionRepository.findAll().stream()
                .collect(Collectors.groupingBy(t -> t.getAsset().getId()));
        CurrencyConverter converter = exchangeRateService.converter();
        return assetRepository.findAllByOrderBySymbolAsc().stream()
                .map(a -> computeHolding(a, byAsset.getOrDefault(a.getId(), List.of()), converter))
                .toList();
    }

    /**
     * Posiciones a una fecha: solo cuentan las operaciones hasta ese dia (incluido).
     * No hay historico de precios: el valor se calcula con el precio actual de cada cripto.
     */
    @Transactional(readOnly = true)
    public List<CryptoHoldingResponse> holdingsAt(LocalDate date) {
        Map<Long, List<CryptoTransaction>> byAsset = transactionRepository.findAll().stream()
                .filter(t -> !t.getTransactionDate().toLocalDate().isAfter(date))
                .sorted(Comparator.comparing(CryptoTransaction::getTransactionDate))
                .collect(Collectors.groupingBy(t -> t.getAsset().getId()));
        CurrencyConverter converter = exchangeRateService.converter();
        return assetRepository.findAllByOrderBySymbolAsc().stream()
                .map(a -> computeHolding(a, byAsset.getOrDefault(a.getId(), List.of()), converter))
                .toList();
    }

    @Transactional(readOnly = true)
    public CryptoHoldingResponse holding(Long assetId) {
        CryptoAsset asset = getEntity(assetId);
        return computeHolding(asset, transactionRepository.findByAssetIdOrderByTransactionDateAsc(assetId),
                exchangeRateService.converter());
    }

    /** Los importes se pasan a la moneda del activo al cambio del dia de cada operacion. */
    private CryptoHoldingResponse computeHolding(CryptoAsset asset, List<CryptoTransaction> txs,
                                                 CurrencyConverter converter) {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal boughtQty = BigDecimal.ZERO;
        BigDecimal invested = BigDecimal.ZERO;
        BigDecimal soldProceeds = BigDecimal.ZERO;

        for (CryptoTransaction t : txs) {
            BigDecimal q = t.getQuantity();
            quantity = t.getType().isInflow() ? quantity.add(q) : quantity.subtract(q);

            if (t.getType() == CryptoTransactionType.BUY) {
                BigDecimal fiat = tradeAmount(t, asset, converter);
                BigDecimal fiatFee = fiatFee(t, asset, converter);
                boughtQty = boughtQty.add(q);
                invested = invested.add(fiat).add(fiatFee);
            } else if (t.getType() == CryptoTransactionType.SELL) {
                BigDecimal fiat = tradeAmount(t, asset, converter);
                BigDecimal fiatFee = fiatFee(t, asset, converter);
                soldProceeds = soldProceeds.add(fiat).subtract(fiatFee);
            }
            // Comision pagada en la propia cripto: reduce la cantidad
            if (t.getFee() != null && asset.getSymbol().equalsIgnoreCase(t.getFeeCurrency())) {
                quantity = quantity.subtract(t.getFee());
            }
        }

        BigDecimal avgBuyPrice = boughtQty.signum() > 0
                ? invested.divide(boughtQty, 10, RoundingMode.HALF_UP)
                : null;
        BigDecimal currentValue = asset.getCurrentPrice() != null
                ? quantity.multiply(asset.getCurrentPrice()).setScale(2, RoundingMode.HALF_UP)
                : null;
        BigDecimal unrealized = (currentValue != null && avgBuyPrice != null)
                ? currentValue.subtract(quantity.multiply(avgBuyPrice)).setScale(2, RoundingMode.HALF_UP)
                : null;

        return new CryptoHoldingResponse(asset.getId(), asset.getSymbol(), asset.getName(),
                quantity.stripTrailingZeros(), invested.setScale(2, RoundingMode.HALF_UP),
                soldProceeds.setScale(2, RoundingMode.HALF_UP), avgBuyPrice, asset.getCurrentPrice(),
                currentValue, unrealized, asset.getPriceCurrency());
    }

    private BigDecimal tradeAmount(CryptoTransaction t, CryptoAsset asset, CurrencyConverter converter) {
        return converter.convert(t.getQuantity().multiply(t.getPricePerUnit()), t.getFiatCurrency(),
                asset.getPriceCurrency(), t.getTransactionDate().toLocalDate());
    }

    private BigDecimal fiatFee(CryptoTransaction t, CryptoAsset asset, CurrencyConverter converter) {
        if (!isFiatFee(t, asset)) {
            return BigDecimal.ZERO;
        }
        // La comision puede estar en otra cripto (ej. BNB), sin tipo de cambio: se suma tal cual
        boolean convertible = converter.supports(t.getFeeCurrency()) && converter.supports(asset.getPriceCurrency());
        return convertible
                ? converter.convert(t.getFee(), t.getFeeCurrency(), asset.getPriceCurrency(), t.getTransactionDate().toLocalDate())
                : t.getFee();
    }

    private boolean isFiatFee(CryptoTransaction t, CryptoAsset asset) {
        return t.getFee() != null && t.getFeeCurrency() != null
                && !t.getFeeCurrency().equalsIgnoreCase(asset.getSymbol());
    }

    CryptoAsset getEntity(Long id) {
        return assetRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Cripto", id));
    }

    private void apply(CryptoAsset asset, CryptoAssetRequest request) {
        asset.setSymbol(request.symbol().trim().toUpperCase(Locale.ROOT));
        asset.setName(request.name().trim());
        asset.setExternalId(request.externalId());
        if (request.currentPrice() != null
                && (asset.getCurrentPrice() == null || asset.getCurrentPrice().compareTo(request.currentPrice()) != 0)) {
            asset.setCurrentPrice(request.currentPrice());
            asset.setPriceUpdatedAt(Instant.now());
        }
        if (request.priceCurrency() != null) {
            asset.setPriceCurrency(request.priceCurrency());
        }
        asset.setNotes(request.notes());
    }
}
