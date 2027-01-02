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
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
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

    /** Pone (o quita, con precio null) el precio objetivo de venta. Sin moneda, la del precio actual. */
    public CryptoAssetResponse updateTargetPrice(Long id, BigDecimal price, String currency) {
        CryptoAsset asset = getEntity(id);
        asset.setTargetPrice(price);
        asset.setTargetPriceCurrency(price == null ? null : currency != null ? currency : asset.getPriceCurrency());
        return CryptoAssetResponse.from(asset);
    }

    /** Marca o quita la moneda de favoritos. */
    public CryptoAssetResponse updateFavorite(Long id, boolean favorite) {
        CryptoAsset asset = getEntity(id);
        asset.setFavorite(favorite);
        return CryptoAssetResponse.from(asset);
    }

    public void delete(Long id) {
        assetRepository.delete(getEntity(id));
    }

    // ---------- Posiciones (holdings) ----------

    @Transactional(readOnly = true)
    public List<CryptoHoldingResponse> holdings() {
        return holdings(null);
    }

    /**
     * Posiciones con los importes (invertido, valor, ganancia) en {@code currency}, o en la moneda del precio de
     * cada cripto si es {@code null}. Los precios siguen en la moneda del precio.
     */
    @Transactional(readOnly = true)
    public List<CryptoHoldingResponse> holdings(String currency) {
        Map<Long, List<CryptoTransaction>> byAsset = transactionRepository.findAll().stream()
                .sorted(Comparator.comparing(CryptoTransaction::getTransactionDate))
                .collect(Collectors.groupingBy(t -> t.getAsset().getId()));
        CurrencyConverter converter = exchangeRateService.converter();
        LocalDate today = LocalDate.now();
        return assetRepository.findAllByOrderBySymbolAsc().stream()
                .map(a -> computeHolding(a, byAsset.getOrDefault(a.getId(), List.of()), converter, currency, today))
                .toList();
    }

    /**
     * Posiciones a una fecha: solo cuentan las operaciones hasta ese dia (incluido).
     * No hay historico de precios: el valor se calcula con el precio actual de cada cripto.
     */
    @Transactional(readOnly = true)
    public List<CryptoHoldingResponse> holdingsAt(LocalDate date) {
        return holdingsTimeline().apply(date);
    }

    /**
     * Posiciones a cualquier fecha (como {@link #holdingsAt}) leyendo la base de datos una sola vez: para calcular
     * muchas fechas seguidas (evolucion del patrimonio). Usar dentro de la misma transaccion.
     */
    @Transactional(readOnly = true)
    public Function<LocalDate, List<CryptoHoldingResponse>> holdingsTimeline() {
        return holdingsTimeline(null);
    }

    /** Como {@link #holdingsTimeline()}, con los importes en {@code currency} (cada operacion al cambio de su dia). */
    @Transactional(readOnly = true)
    public Function<LocalDate, List<CryptoHoldingResponse>> holdingsTimeline(String currency) {
        List<CryptoTransaction> all = transactionRepository.findAll().stream()
                .sorted(Comparator.comparing(CryptoTransaction::getTransactionDate))
                .toList();
        List<CryptoAsset> assets = assetRepository.findAllByOrderBySymbolAsc();
        CurrencyConverter converter = exchangeRateService.converter();
        return date -> {
            Map<Long, List<CryptoTransaction>> byAsset = all.stream()
                    .filter(t -> !t.getTransactionDate().toLocalDate().isAfter(date))
                    .collect(Collectors.groupingBy(t -> t.getAsset().getId()));
            return assets.stream()
                    .map(a -> computeHolding(a, byAsset.getOrDefault(a.getId(), List.of()), converter, currency, date))
                    .toList();
        };
    }

    @Transactional(readOnly = true)
    public CryptoHoldingResponse holding(Long assetId) {
        return holding(assetId, null);
    }

    /** Como {@link #holdings(String)}, para una sola cripto. */
    @Transactional(readOnly = true)
    public CryptoHoldingResponse holding(Long assetId, String currency) {
        CryptoAsset asset = getEntity(assetId);
        return computeHolding(asset, transactionRepository.findByAssetIdOrderByTransactionDateAsc(assetId),
                exchangeRateService.converter(), currency, LocalDate.now());
    }

    /** Orden en el que se aplican las operaciones: por fecha y, a igual fecha, por orden de alta (las nuevas, al final). */
    static final Comparator<CryptoTransaction> CHRONOLOGICAL = Comparator.comparing(CryptoTransaction::getTransactionDate)
            .thenComparing(CryptoTransaction::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    /**
     * Comprueba que, recorriendo las operaciones por fecha, nunca se vende, se saca o se paga en comisiones
     * mas cantidad de la que hay en cartera.
     */
    void checkQuantities(CryptoAsset asset, List<CryptoTransaction> txs) {
        BigDecimal quantity = BigDecimal.ZERO;
        for (CryptoTransaction t : txs.stream().sorted(CHRONOLOGICAL).toList()) {
            BigDecimal out = t.getType().isInflow() ? t.getQuantity().negate() : t.getQuantity();
            if (isOwnCoinFee(t, asset)) {
                out = out.add(t.getFee());
            }
            if (out.compareTo(quantity) > 0) {
                throw new BusinessException("El " + t.getTransactionDate().toLocalDate() + " solo tenias "
                        + quantity.stripTrailingZeros().toPlainString() + " " + asset.getSymbol()
                        + ": no puedes vender ni sacar mas de lo que tienes");
            }
            quantity = quantity.subtract(out);
        }
    }

    /**
     * Recorre las operaciones por fecha con el metodo del coste medio:
     * <ul>
     *   <li>Compra: suma la cantidad y su coste (comisiones en fiat incluidas).</li>
     *   <li>Venta: saca la parte proporcional del coste; lo cobrado (menos comisiones) menos ese coste es
     *       beneficio realizado.</li>
     *   <li>Entrada (de otra wallet propia): entra al coste medio que hubiera; sin coste si no habia nada.
     *       Salida: saca la parte proporcional del coste, sin beneficio.</li>
     *   <li>Staking y airdrop: entran sin coste (todo su valor es beneficio).</li>
     *   <li>Comision pagada en la propia cripto: reduce la cantidad, no el coste.</li>
     * </ul>
     * Las compras y ventas se pasan a la moneda de los importes al cambio del dia de cada operacion; el valor
     * actual, al cambio de {@code valuationDate}. El coste medio va en la moneda del precio.
     */
    private CryptoHoldingResponse computeHolding(CryptoAsset asset, List<CryptoTransaction> txs,
                                                 CurrencyConverter converter, String currency, LocalDate valuationDate) {
        String priceCurrency = asset.getPriceCurrency();
        String amountCurrency = currency != null ? currency : priceCurrency;
        BigDecimal quantity = BigDecimal.ZERO;
        // Coste de lo que hay en cartera, en la moneda de los importes y en la del precio
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal costInPriceCurrency = BigDecimal.ZERO;
        BigDecimal invested = BigDecimal.ZERO;
        BigDecimal soldProceeds = BigDecimal.ZERO;
        BigDecimal realized = BigDecimal.ZERO;

        for (CryptoTransaction t : txs.stream().sorted(CHRONOLOGICAL).toList()) {
            BigDecimal q = t.getQuantity();
            switch (t.getType()) {
                case BUY -> {
                    BigDecimal amount = tradeAmount(t, amountCurrency, converter).add(fiatFee(t, asset, amountCurrency, converter));
                    invested = invested.add(amount);
                    cost = cost.add(amount);
                    costInPriceCurrency = costInPriceCurrency.add(tradeAmount(t, priceCurrency, converter))
                            .add(fiatFee(t, asset, priceCurrency, converter));
                    quantity = quantity.add(q);
                }
                case SELL, TRANSFER_OUT -> {
                    // Si los datos no cuadran (se saca mas de lo que hay), sale todo el coste
                    BigDecimal share = quantity.signum() > 0 && q.compareTo(quantity) < 0
                            ? q.divide(quantity, MathContext.DECIMAL128) : BigDecimal.ONE;
                    BigDecimal soldCost = cost.multiply(share);
                    if (t.getType() == CryptoTransactionType.SELL) {
                        BigDecimal proceeds = tradeAmount(t, amountCurrency, converter).subtract(fiatFee(t, asset, amountCurrency, converter));
                        soldProceeds = soldProceeds.add(proceeds);
                        realized = realized.add(proceeds).subtract(soldCost);
                    }
                    cost = cost.subtract(soldCost);
                    costInPriceCurrency = costInPriceCurrency.subtract(costInPriceCurrency.multiply(share));
                    quantity = quantity.subtract(q);
                }
                case TRANSFER_IN -> {
                    if (quantity.signum() > 0) {
                        BigDecimal ratio = q.divide(quantity, MathContext.DECIMAL128);
                        cost = cost.add(cost.multiply(ratio));
                        costInPriceCurrency = costInPriceCurrency.add(costInPriceCurrency.multiply(ratio));
                    }
                    quantity = quantity.add(q);
                }
                case STAKING_REWARD, AIRDROP -> quantity = quantity.add(q);
            }
            if (isOwnCoinFee(t, asset)) {
                quantity = quantity.subtract(t.getFee());
            }
        }

        boolean holds = quantity.signum() > 0;
        if (!holds) {
            cost = BigDecimal.ZERO;
            costInPriceCurrency = BigDecimal.ZERO;
        }
        BigDecimal averageCost = holds ? costInPriceCurrency.divide(quantity, 10, RoundingMode.HALF_UP) : null;
        BigDecimal costBasis = cost.setScale(2, RoundingMode.HALF_UP);
        BigDecimal currentValue = asset.getCurrentPrice() != null
                ? converter.convert(quantity.multiply(asset.getCurrentPrice()), priceCurrency, amountCurrency, valuationDate)
                        .setScale(2, RoundingMode.HALF_UP)
                : null;
        BigDecimal unrealized = currentValue != null ? currentValue.subtract(costBasis) : null;
        BigDecimal realizedRounded = realized.setScale(2, RoundingMode.HALF_UP);
        // Sin precio, el beneficio total solo se conoce si ya no queda nada
        BigDecimal total = unrealized != null ? unrealized.add(realizedRounded) : (holds ? null : realizedRounded);

        return new CryptoHoldingResponse(asset.getId(), asset.getSymbol(), asset.getName(),
                quantity.stripTrailingZeros(), invested.setScale(2, RoundingMode.HALF_UP),
                soldProceeds.setScale(2, RoundingMode.HALF_UP), averageCost, asset.getCurrentPrice(),
                currentValue, costBasis, unrealized, realizedRounded, total, amountCurrency, priceCurrency);
    }

    private static boolean isOwnCoinFee(CryptoTransaction t, CryptoAsset asset) {
        return t.getFee() != null && asset.getSymbol().equalsIgnoreCase(t.getFeeCurrency());
    }

    private BigDecimal tradeAmount(CryptoTransaction t, String currency, CurrencyConverter converter) {
        return converter.convert(t.getQuantity().multiply(t.getPricePerUnit()), t.getFiatCurrency(),
                currency, t.getTransactionDate().toLocalDate());
    }

    private BigDecimal fiatFee(CryptoTransaction t, CryptoAsset asset, String currency, CurrencyConverter converter) {
        if (!isFiatFee(t, asset)) {
            return BigDecimal.ZERO;
        }
        // La comision puede estar en otra cripto (ej. BNB), sin tipo de cambio: se suma tal cual
        boolean convertible = converter.supports(t.getFeeCurrency()) && converter.supports(currency);
        return convertible
                ? converter.convert(t.getFee(), t.getFeeCurrency(), currency, t.getTransactionDate().toLocalDate())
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
