package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.InvestmentPriceRefreshResponse;
import com.eduoliva.portfolioapi.dto.MarketSearchResponse;
import com.eduoliva.portfolioapi.entity.InvestmentAsset;
import com.eduoliva.portfolioapi.repository.InvestmentAssetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Precios de acciones, ETF y fondos desde Yahoo Finance: busqueda y actualizacion de los que tienen simbolo. */
@Service
@RequiredArgsConstructor
@Transactional
public class InvestmentPriceService {

    /** Lo que se reutiliza una consulta: la pagina de inversiones pide precios cada 2 min. */
    private static final Duration PRICES_TTL = Duration.ofSeconds(100);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final MarketPriceClient client;
    private final InvestmentAssetRepository assetRepository;
    private final ExchangeRateUpdater rateUpdater;

    private volatile Cached lastRefresh;

    private record Cached(InvestmentPriceRefreshResponse value, Instant at, String key) {
        boolean isFresh() {
            return at.plus(PRICES_TTL).isAfter(Instant.now());
        }
    }

    /** Busca por nombre, ticker o ISIN; marca los que ya estan dados de alta. */
    @Transactional(readOnly = true)
    public List<MarketSearchResponse> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        Map<String, Long> owned = assetRepository.findAll().stream()
                .collect(Collectors.toMap(a -> a.getSymbol().toUpperCase(Locale.ROOT), InvestmentAsset::getId, (a, b) -> a));
        return client.search(query.trim()).stream()
                .map(r -> new MarketSearchResponse(r.symbol(), r.name(), r.type(), r.exchange(),
                        owned.get(r.symbol().toUpperCase(Locale.ROOT))))
                .toList();
    }

    /**
     * Pide el precio actual y la variacion del dia de los activos con simbolo de Yahoo y los guarda.
     * Con {@code force = false}, si se consulto hace menos de 100 segundos se devuelve lo mismo.
     */
    public InvestmentPriceRefreshResponse refresh(boolean force) {
        List<InvestmentAsset> assets = assetRepository.findAllByOrderBySymbolAsc();
        List<InvestmentAsset> linked = assets.stream().filter(a -> a.getPriceSymbol() != null).toList();
        List<String> notLinked = assets.stream().filter(a -> a.getPriceSymbol() == null).map(InvestmentAsset::getSymbol).toList();
        String key = linked.stream().map(a -> a.getId() + ":" + a.getPriceSymbol()).collect(Collectors.joining(","));
        Cached cached = lastRefresh;
        if (!force && cached != null && cached.key().equals(key) && cached.isFresh()) {
            return cached.value();
        }

        Instant now = Instant.now();
        List<InvestmentPriceRefreshResponse.Quote> quotes = new ArrayList<>();
        if (!linked.isEmpty()) {
            Map<String, MarketPriceClient.Spark> prices = client.prices(linked.stream().map(InvestmentAsset::getPriceSymbol).distinct().toList());
            Map<String, MarketPriceClient.Spark> bySymbol = prices.entrySet().stream()
                    .collect(Collectors.toMap(e -> e.getKey().toUpperCase(Locale.ROOT), Map.Entry::getValue, (a, b) -> a));
            for (InvestmentAsset asset : linked) {
                MarketPriceClient.Spark spark = bySymbol.get(asset.getPriceSymbol().toUpperCase(Locale.ROOT));
                if (spark == null || spark.price() == null) {
                    continue;
                }
                BigDecimal price = asset.isMinorUnits() ? spark.price().divide(HUNDRED, 10, RoundingMode.HALF_UP) : spark.price();
                asset.setCurrentPrice(price);
                asset.setDayChangePercent(spark.changePercent());
                asset.setPriceUpdatedAt(now);
                quotes.add(new InvestmentPriceRefreshResponse.Quote(asset.getId(), asset.getSymbol(), price,
                        spark.changePercent(), asset.getCurrency()));
            }
            // Tipo de cambio de hoy de las monedas en uso (para pasar los valores a EUR/USD)
            linked.stream().map(InvestmentAsset::getCurrency).distinct().forEach(c -> rateUpdater.ensure(c, LocalDate.now()));
        }
        InvestmentPriceRefreshResponse response = new InvestmentPriceRefreshResponse(quotes, notLinked, now);
        lastRefresh = new Cached(response, now, key);
        return response;
    }

    /** Precio actual de cada activo enlazado, por id (para quien solo necesita leerlo). */
    @Transactional(readOnly = true)
    public Map<Long, InvestmentAsset> linkedAssets() {
        return assetRepository.findByPriceSymbolNotNull().stream().collect(Collectors.toMap(InvestmentAsset::getId, Function.identity()));
    }
}
