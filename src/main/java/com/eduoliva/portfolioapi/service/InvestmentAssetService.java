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
    private final ExchangeRateService exchangeRateService;
    private final ExchangeRateUpdater rateUpdater;
    private final MarketPriceClient marketClient;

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

    /**
     * Da de alta un valor de Yahoo Finance (o devuelve el que ya existe con ese simbolo) con su nombre, tipo, moneda y
     * precio actual. Desde entonces su precio se actualiza solo.
     */
    public InvestmentAssetResponse createFromMarket(String symbol) {
        String clean = symbol.trim().toUpperCase(Locale.ROOT);
        java.util.Optional<InvestmentAsset> existing = assetRepository.findBySymbolIgnoreCase(clean);
        if (existing.isPresent()) {
            return InvestmentAssetResponse.from(existing.get());
        }
        MarketPriceClient.Quote quote = marketClient.quote(clean)
                .orElseThrow(() -> new BusinessException("No se encuentra el valor " + clean + " en Yahoo Finance"));
        InvestmentAsset asset = new InvestmentAsset();
        asset.setSymbol(quote.symbol().toUpperCase(Locale.ROOT));
        asset.setName(quote.name().length() > 150 ? quote.name().substring(0, 150) : quote.name());
        asset.setType(quote.type());
        asset.setCurrency(quote.currency());
        asset.setPriceSymbol(quote.symbol());
        asset.setMinorUnits(quote.minorUnits());
        asset.setCurrentPrice(quote.price());
        asset.setDayChangePercent(quote.changePercent());
        asset.setPriceUpdatedAt(Instant.now());
        // Para pasar sus importes a EUR/USD hace falta el tipo de cambio de su moneda
        rateUpdater.ensure(quote.currency(), LocalDate.now());
        return InvestmentAssetResponse.from(assetRepository.save(asset));
    }

    /** Pone (o quita, con precio null) el precio objetivo de venta. Sin moneda, la de cotizacion. */
    public InvestmentAssetResponse updateTargetPrice(Long id, BigDecimal price, String currency) {
        InvestmentAsset asset = getEntity(id);
        asset.setTargetPrice(price);
        asset.setTargetPriceCurrency(price == null ? null : currency != null ? currency : asset.getCurrency());
        return InvestmentAssetResponse.from(asset);
    }

    // ---------- Posiciones (holdings) ----------

    @Transactional(readOnly = true)
    public List<InvestmentHoldingResponse> holdings() {
        return holdings(null);
    }

    /**
     * Posiciones con los importes en {@code currency} (cada operacion al cambio de su dia; el valor, al de hoy).
     * Sin moneda, cada una en la suya.
     */
    @Transactional(readOnly = true)
    public List<InvestmentHoldingResponse> holdings(String currency) {
        Map<Long, List<InvestmentTransaction>> byAsset = transactionRepository.findAllByOrderByTransactionDateAscIdAsc()
                .stream().collect(Collectors.groupingBy(t -> t.getAsset().getId()));
        CurrencyConverter converter = exchangeRateService.converter();
        LocalDate today = LocalDate.now();
        return assetRepository.findAllByOrderBySymbolAsc().stream()
                .map(a -> computeHolding(a, byAsset.getOrDefault(a.getId(), List.of()), converter, currency, today))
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
        return holdingsTimeline(null);
    }

    /** Como {@link #holdingsTimeline()}, con los importes en {@code currency} (cada operacion al cambio de su dia). */
    @Transactional(readOnly = true)
    public Function<LocalDate, List<InvestmentHoldingResponse>> holdingsTimeline(String currency) {
        List<InvestmentTransaction> all = transactionRepository.findAllByOrderByTransactionDateAscIdAsc();
        List<InvestmentAsset> assets = assetRepository.findAllByOrderBySymbolAsc();
        CurrencyConverter converter = currency == null ? null : exchangeRateService.converter();
        return date -> {
            Map<Long, List<InvestmentTransaction>> byAsset = all.stream()
                    .filter(t -> !t.getTransactionDate().isAfter(date))
                    .collect(Collectors.groupingBy(t -> t.getAsset().getId()));
            return assets.stream()
                    .map(a -> computeHolding(a, byAsset.getOrDefault(a.getId(), List.of()), converter, currency, date))
                    .toList();
        };
    }

    @Transactional(readOnly = true)
    public InvestmentHoldingResponse holding(Long assetId) {
        InvestmentAsset asset = getEntity(assetId);
        return computeHolding(asset, transactionRepository.findByAssetIdOrderByTransactionDateAscIdAsc(assetId), null, null, LocalDate.now());
    }

    /**
     * Recorre las operaciones en orden cronologico. Falla si en algun momento se venden mas titulos de los que hay.
     * Con {@code currency}, los importes se pasan a esa moneda (cada operacion al cambio de su dia; el valor, al de
     * {@code valuationDate}); el coste medio sigue en la moneda de cotizacion.
     */
    static InvestmentHoldingResponse computeHolding(InvestmentAsset asset, List<InvestmentTransaction> txs,
                                                    CurrencyConverter converter, String currency, LocalDate valuationDate) {
        String priceCurrency = asset.getCurrency();
        String amountCurrency = currency != null && converter != null ? currency : priceCurrency;
        java.util.function.BiFunction<BigDecimal, LocalDate, BigDecimal> toAmount = (value, day) ->
                amountCurrency.equals(priceCurrency) ? value : converter.convert(value, priceCurrency, amountCurrency, day);
        BigDecimal quantity = BigDecimal.ZERO;
        // Coste de lo que queda en la moneda de los importes, y en la de cotizacion (para el coste medio)
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal costInPriceCurrency = BigDecimal.ZERO;
        BigDecimal realized = BigDecimal.ZERO;
        BigDecimal dividends = BigDecimal.ZERO;
        BigDecimal invested = BigDecimal.ZERO;
        BigDecimal soldProceeds = BigDecimal.ZERO;

        for (InvestmentTransaction t : txs) {
            BigDecimal q = t.getQuantity();
            BigDecimal expenses = orZero(t.getFee()).add(orZero(t.getTax()));
            LocalDate day = t.getTransactionDate();
            switch (t.getType()) {
                case BUY -> {
                    BigDecimal paid = q.multiply(t.getPricePerUnit()).add(expenses);
                    BigDecimal amount = toAmount.apply(paid, day);
                    quantity = quantity.add(q);
                    cost = cost.add(amount);
                    costInPriceCurrency = costInPriceCurrency.add(paid);
                    invested = invested.add(amount);
                }
                case SPLIT -> quantity = quantity.add(q);
                case SELL -> {
                    if (q.compareTo(quantity) > 0) {
                        throw new BusinessException("El " + t.getTransactionDate() + " se venden mas titulos de "
                                + asset.getSymbol() + " de los que hay en cartera");
                    }
                    BigDecimal share = q.compareTo(quantity) == 0 ? BigDecimal.ONE : q.divide(quantity, MathContext.DECIMAL128);
                    BigDecimal soldCost = cost.multiply(share);
                    BigDecimal proceeds = toAmount.apply(q.multiply(t.getPricePerUnit()).subtract(expenses), day);
                    realized = realized.add(proceeds).subtract(soldCost);
                    soldProceeds = soldProceeds.add(proceeds);
                    quantity = quantity.subtract(q);
                    cost = cost.subtract(soldCost);
                    costInPriceCurrency = costInPriceCurrency.subtract(costInPriceCurrency.multiply(share));
                }
                case DIVIDEND -> dividends = dividends.add(toAmount.apply(t.getGrossAmount().subtract(expenses), day));
            }
        }

        boolean holds = quantity.signum() > 0;
        BigDecimal averageCost = holds ? costInPriceCurrency.divide(quantity, 6, RoundingMode.HALF_UP) : null;
        BigDecimal costBasis = (holds ? cost : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal currentValue = asset.getCurrentPrice() != null
                ? toAmount.apply(quantity.multiply(asset.getCurrentPrice()), valuationDate).setScale(2, RoundingMode.HALF_UP)
                : null;
        BigDecimal unrealized = currentValue != null ? currentValue.subtract(costBasis) : null;
        BigDecimal realizedRounded = realized.setScale(2, RoundingMode.HALF_UP);
        BigDecimal dividendsRounded = dividends.setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = unrealized != null ? unrealized.add(realizedRounded).add(dividendsRounded)
                : holds ? null : realizedRounded.add(dividendsRounded);

        return new InvestmentHoldingResponse(asset.getId(), asset.getSymbol(), asset.getName(), asset.getType(),
                quantity.stripTrailingZeros(), costBasis, averageCost, asset.getCurrentPrice(), currentValue,
                unrealized, realizedRounded, dividendsRounded, amountCurrency,
                invested.setScale(2, RoundingMode.HALF_UP), soldProceeds.setScale(2, RoundingMode.HALF_UP), total,
                priceCurrency, asset.getDayChangePercent());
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
