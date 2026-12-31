package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CryptoEvolutionResponse;
import com.eduoliva.portfolioapi.dto.CryptoHoldingResponse;
import com.eduoliva.portfolioapi.entity.CryptoAsset;
import com.eduoliva.portfolioapi.exception.ExternalServiceException;
import com.eduoliva.portfolioapi.repository.CryptoAssetRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Evolucion de la cartera de cripto dia a dia: la cantidad que habia de cada moneda (segun las operaciones hasta ese
 * dia) por su precio de cierre, todo lo aportado (compras) y todo lo retirado (ventas) hasta entonces. Asi se ve si sube por lo que
 * se ha metido o porque las monedas se revalorizan.
 *
 * <p>Los cierres historicos salen de la API propia de precios (CoinMarketCap), por el id de cada moneda y todas en una
 * sola peticion. Los dias pasados no cambian: se guardan en memoria y se vuelven a pedir como mucho una vez al dia
 * (antes si falta el cierre de ayer), para gastar pocos creditos de CoinMarketCap.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CryptoEvolutionService {

    /** Como mucho, un año hacia atras. */
    public static final int MAX_DAYS = 366;
    private static final Duration HISTORY_TTL = Duration.ofHours(24);
    /** Si aun no esta el cierre de ayer, se reintenta pasado este tiempo. */
    private static final Duration MISSING_DAY_RETRY = Duration.ofHours(1);
    private static final String HISTORY_CURRENCY = "USD";

    private final CryptoAssetService assetService;
    private final CryptoAssetRepository assetRepository;
    private final CryptoPriceClient priceClient;
    private final ExchangeRateService exchangeRateService;

    /** Cierres guardados por id de CoinMarketCap. */
    private final Map<String, Cached> history = new ConcurrentHashMap<>();

    private record Cached(NavigableMap<LocalDate, BigDecimal> closes, Instant at) {

        boolean isFresh(LocalDate yesterday) {
            Duration age = Duration.between(at, Instant.now());
            boolean complete = !closes.isEmpty() && !closes.lastKey().isBefore(yesterday);
            return age.compareTo(complete ? HISTORY_TTL : MISSING_DAY_RETRY) < 0;
        }
    }

    @Transactional(readOnly = true)
    public CryptoEvolutionResponse evolution(int days, String currency) {
        int span = Math.clamp(days, 2, MAX_DAYS);
        String target = currency != null ? currency : exchangeRateService.getBaseCurrency();
        LocalDate today = LocalDate.now();
        LocalDate first = today.minusDays(span - 1L);
        CurrencyConverter converter = exchangeRateService.converter();
        Function<LocalDate, List<CryptoHoldingResponse>> timeline = assetService.holdingsTimeline(target);
        Map<Long, CryptoAsset> assets = assetRepository.findAll().stream()
                .collect(Collectors.toMap(CryptoAsset::getId, a -> a));

        // Solo hace falta el historico de las monedas con alguna operacion
        List<CryptoAsset> used = timeline.apply(today).stream()
                .filter(h -> h.totalInvested().signum() != 0 || h.quantity().signum() != 0 || h.totalSoldProceeds().signum() != 0)
                .map(h -> assets.get(h.assetId()))
                .filter(java.util.Objects::nonNull)
                .toList();
        Map<String, NavigableMap<LocalDate, BigDecimal>> closesById = closes(used, today);
        List<String> withoutHistory = new ArrayList<>();
        Map<Long, NavigableMap<LocalDate, BigDecimal>> closes = new HashMap<>();
        for (CryptoAsset a : used) {
            NavigableMap<LocalDate, BigDecimal> c = a.getExternalId() == null ? null : closesById.get(a.getExternalId());
            if (c == null || c.isEmpty()) {
                withoutHistory.add(a.getSymbol());
            } else {
                closes.put(a.getId(), c);
            }
        }

        List<CryptoEvolutionResponse.Point> points = new ArrayList<>();
        for (LocalDate d = first; !d.isAfter(today); d = d.plusDays(1)) {
            BigDecimal value = BigDecimal.ZERO;
            BigDecimal contributed = BigDecimal.ZERO;
            BigDecimal withdrawn = BigDecimal.ZERO;
            for (CryptoHoldingResponse h : timeline.apply(d)) {
                contributed = contributed.add(h.totalInvested());
                withdrawn = withdrawn.add(h.totalSoldProceeds());
                if (h.quantity().signum() > 0) {
                    value = value.add(valueOn(d, today, h.quantity(), assets.get(h.assetId()), closes.get(h.assetId()), target, converter));
                }
            }
            points.add(new CryptoEvolutionResponse.Point(d, value.setScale(2, RoundingMode.HALF_UP),
                    contributed.setScale(2, RoundingMode.HALF_UP), withdrawn.setScale(2, RoundingMode.HALF_UP)));
        }
        return new CryptoEvolutionResponse(target, points, withoutHistory);
    }

    /** Cierre de una moneda en un dia (o el ultimo anterior), en {@code currency}, para las operaciones recurrentes atrasadas. */
    @Transactional(readOnly = true)
    public BigDecimal closeOn(CryptoAsset asset, LocalDate day, String currency) {
        if (asset.getExternalId() == null) {
            return null;
        }
        NavigableMap<LocalDate, BigDecimal> c = closes(List.of(asset), LocalDate.now()).get(asset.getExternalId());
        Map.Entry<LocalDate, BigDecimal> close = c == null ? null : c.floorEntry(day);
        if (close == null) {
            return null;
        }
        return exchangeRateService.converter().convert(close.getValue(), HISTORY_CURRENCY, currency, day);
    }

    /** Valor de una cantidad un dia: con su cierre de ese dia (o el ultimo anterior); hoy y sin historico, con el precio actual. */
    private static BigDecimal valueOn(LocalDate day, LocalDate today, BigDecimal quantity, CryptoAsset asset,
                                      NavigableMap<LocalDate, BigDecimal> closes, String target, CurrencyConverter converter) {
        if (asset == null) {
            return BigDecimal.ZERO;
        }
        Map.Entry<LocalDate, BigDecimal> close = closes == null ? null : closes.floorEntry(day);
        if (day.isBefore(today) && close != null) {
            return converter.convert(quantity.multiply(close.getValue()), HISTORY_CURRENCY, target, day);
        }
        if (asset.getCurrentPrice() != null) {
            return converter.convert(quantity.multiply(asset.getCurrentPrice()), asset.getPriceCurrency(), target, day);
        }
        return close != null ? converter.convert(quantity.multiply(close.getValue()), HISTORY_CURRENCY, target, day) : BigDecimal.ZERO;
    }

    /** Cierres del ultimo año de esas monedas: los guardados si son recientes; el resto, en una sola peticion. */
    private Map<String, NavigableMap<LocalDate, BigDecimal>> closes(List<CryptoAsset> assets, LocalDate today) {
        LocalDate yesterday = today.minusDays(1);
        Map<String, NavigableMap<LocalDate, BigDecimal>> result = new HashMap<>();
        List<String> missing = new ArrayList<>();
        for (CryptoAsset a : assets) {
            String id = a.getExternalId();
            if (id == null || result.containsKey(id)) {
                continue;
            }
            Cached cached = history.get(id);
            if (cached != null && cached.isFresh(yesterday)) {
                result.put(id, cached.closes());
            } else {
                missing.add(id);
            }
        }
        if (!missing.isEmpty()) {
            try {
                Map<String, Map<LocalDate, BigDecimal>> fetched = priceClient.dailyCloses(missing,
                        today.minusDays(MAX_DAYS), yesterday, HISTORY_CURRENCY);
                Instant now = Instant.now();
                for (String id : missing) {
                    NavigableMap<LocalDate, BigDecimal> c = new TreeMap<>(fetched.getOrDefault(id, Map.of()));
                    history.put(id, new Cached(c, now));
                    result.put(id, c);
                }
            } catch (ExternalServiceException e) {
                // Sin servicio de precios: mejor lo ultimo que se tenia que nada
                log.warn("No se pudo leer el historico de precios: {}", e.getMessage());
                for (String id : missing) {
                    Cached cached = history.get(id);
                    if (cached != null) {
                        result.put(id, cached.closes());
                    }
                }
            }
        }
        return result;
    }
}
