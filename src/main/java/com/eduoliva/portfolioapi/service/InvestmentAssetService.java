package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.InvestmentAssetRequest;
import com.eduoliva.portfolioapi.dto.InvestmentAssetResponse;
import com.eduoliva.portfolioapi.dto.InvestmentHoldingResponse;
import com.eduoliva.portfolioapi.entity.InvestmentAsset;
import com.eduoliva.portfolioapi.entity.InvestmentTransaction;
import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.InvestmentAssetRepository;
import com.eduoliva.portfolioapi.repository.InvestmentTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class InvestmentAssetService {

    private final InvestmentAssetRepository assetRepository;
    private final InvestmentTransactionRepository transactionRepository;

    @Transactional(readOnly = true)
    public List<InvestmentAssetResponse> findAll(InvestmentAssetType type) {
        List<InvestmentAsset> assets = type != null
                ? assetRepository.findByTypeOrderBySymbolAsc(type)
                : assetRepository.findAllByOrderBySymbolAsc();
        return assets.stream().map(InvestmentAssetResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public InvestmentAssetResponse findById(Long id) {
        return InvestmentAssetResponse.from(getEntity(id));
    }

    public InvestmentAssetResponse create(InvestmentAssetRequest request) {
        if (assetRepository.existsBySymbolIgnoreCase(request.symbol().trim())) {
            throw new BusinessException("Ya existe el activo " + request.symbol());
        }
        InvestmentAsset asset = new InvestmentAsset();
        apply(asset, request);
        return InvestmentAssetResponse.from(assetRepository.save(asset));
    }

    public InvestmentAssetResponse update(Long id, InvestmentAssetRequest request) {
        InvestmentAsset asset = getEntity(id);
        if (assetRepository.existsBySymbolIgnoreCaseAndIdNot(request.symbol().trim(), id)) {
            throw new BusinessException("Ya existe el activo " + request.symbol());
        }
        if (request.currency() != null && !request.currency().equals(asset.getCurrency())
                && transactionRepository.existsByAssetId(id)) {
            throw new BusinessException("No se puede cambiar la moneda de un activo con operaciones");
        }
        apply(asset, request);
        return InvestmentAssetResponse.from(asset);
    }

    public InvestmentAssetResponse updatePrice(Long id, BigDecimal price) {
        InvestmentAsset asset = getEntity(id);
        asset.setCurrentPrice(price);
        asset.setPriceUpdatedAt(Instant.now());
        return InvestmentAssetResponse.from(asset);
    }

    public void delete(Long id) {
        assetRepository.delete(getEntity(id));
    }

    // ---------- Posiciones (holdings) ----------

    @Transactional(readOnly = true)
    public List<InvestmentHoldingResponse> holdings() {
        Map<Long, List<InvestmentTransaction>> byAsset = transactionRepository.findAllByOrderByTransactionDateAscIdAsc()
                .stream().collect(Collectors.groupingBy(t -> t.getAsset().getId()));
        return assetRepository.findAllByOrderBySymbolAsc().stream()
                .map(a -> computeHolding(a, byAsset.getOrDefault(a.getId(), List.of())))
                .toList();
    }

    /**
     * Posiciones a una fecha: solo cuentan las operaciones hasta ese dia (incluido).
     * No hay historico de precios: el valor se calcula con el precio actual de cada activo.
     */
    @Transactional(readOnly = true)
    public List<InvestmentHoldingResponse> holdingsAt(LocalDate date) {
        return holdingsTimeline().apply(date);
    }

    /**
     * Posiciones a cualquier fecha (como {@link #holdingsAt}) leyendo la base de datos una sola vez: para calcular
     * muchas fechas seguidas (evolucion del patrimonio). Usar dentro de la misma transaccion.
     */
    @Transactional(readOnly = true)
    public Function<LocalDate, List<InvestmentHoldingResponse>> holdingsTimeline() {
        List<InvestmentTransaction> all = transactionRepository.findAllByOrderByTransactionDateAscIdAsc();
        List<InvestmentAsset> assets = assetRepository.findAllByOrderBySymbolAsc();
        return date -> {
            Map<Long, List<InvestmentTransaction>> byAsset = all.stream()
                    .filter(t -> !t.getTransactionDate().isAfter(date))
                    .collect(Collectors.groupingBy(t -> t.getAsset().getId()));
            return assets.stream()
                    .map(a -> computeHolding(a, byAsset.getOrDefault(a.getId(), List.of())))
                    .toList();
        };
    }

    @Transactional(readOnly = true)
    public InvestmentHoldingResponse holding(Long assetId) {
        InvestmentAsset asset = getEntity(assetId);
        return computeHolding(asset, transactionRepository.findByAssetIdOrderByTransactionDateAscIdAsc(assetId));
    }

    /** Recorre las operaciones en orden cronologico. Falla si en algun momento se venden mas titulos de los que hay. */
    static InvestmentHoldingResponse computeHolding(InvestmentAsset asset, List<InvestmentTransaction> txs) {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal realized = BigDecimal.ZERO;
        BigDecimal dividends = BigDecimal.ZERO;

        for (InvestmentTransaction t : txs) {
            BigDecimal q = t.getQuantity();
            BigDecimal expenses = orZero(t.getFee()).add(orZero(t.getTax()));
            switch (t.getType()) {
                case BUY -> {
                    quantity = quantity.add(q);
                    cost = cost.add(q.multiply(t.getPricePerUnit())).add(expenses);
                }
                case SPLIT -> quantity = quantity.add(q);
                case SELL -> {
                    if (q.compareTo(quantity) > 0) {
                        throw new BusinessException("El " + t.getTransactionDate() + " se venden mas titulos de "
                                + asset.getSymbol() + " de los que hay en cartera");
                    }
                    BigDecimal soldCost = q.compareTo(quantity) == 0
                            ? cost
                            : cost.multiply(q).divide(quantity, MathContext.DECIMAL128);
                    realized = realized.add(q.multiply(t.getPricePerUnit())).subtract(expenses).subtract(soldCost);
                    quantity = quantity.subtract(q);
                    cost = cost.subtract(soldCost);
                }
                case DIVIDEND -> dividends = dividends.add(t.getGrossAmount()).subtract(expenses);
            }
        }

        BigDecimal averageCost = quantity.signum() > 0 ? cost.divide(quantity, 6, RoundingMode.HALF_UP) : null;
        BigDecimal costBasis = cost.setScale(2, RoundingMode.HALF_UP);
        BigDecimal currentValue = asset.getCurrentPrice() != null
                ? quantity.multiply(asset.getCurrentPrice()).setScale(2, RoundingMode.HALF_UP)
                : null;
        BigDecimal unrealized = currentValue != null ? currentValue.subtract(costBasis) : null;

        return new InvestmentHoldingResponse(asset.getId(), asset.getSymbol(), asset.getName(), asset.getType(),
                quantity.stripTrailingZeros(), costBasis, averageCost, asset.getCurrentPrice(), currentValue,
                unrealized, realized.setScale(2, RoundingMode.HALF_UP), dividends.setScale(2, RoundingMode.HALF_UP),
                asset.getCurrency());
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    InvestmentAsset getEntity(Long id) {
        return assetRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Activo de inversion", id));
    }

    private void apply(InvestmentAsset asset, InvestmentAssetRequest request) {
        asset.setSymbol(request.symbol().trim().toUpperCase(Locale.ROOT));
        asset.setIsin(request.isin());
        asset.setName(request.name().trim());
        asset.setType(request.type());
        if (request.currency() != null) {
            asset.setCurrency(request.currency());
        }
        if (request.currentPrice() != null
                && (asset.getCurrentPrice() == null || asset.getCurrentPrice().compareTo(request.currentPrice()) != 0)) {
            asset.setCurrentPrice(request.currentPrice());
            asset.setPriceUpdatedAt(Instant.now());
        }
        asset.setNotes(request.notes());
    }
}
