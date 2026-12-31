package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CryptoEvolutionResponse;
import com.eduoliva.portfolioapi.dto.InvestmentHoldingResponse;
import com.eduoliva.portfolioapi.entity.InvestmentAsset;
import com.eduoliva.portfolioapi.exception.ExternalServiceException;
import com.eduoliva.portfolioapi.repository.InvestmentAssetRepository;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Evolucion de todas las inversiones dia a dia: la de cripto (ver {@link CryptoEvolutionService}) mas la de acciones,
 * ETF y fondos, cada una con su cierre de ese dia (Yahoo Finance) y lo aportado y retirado hasta entonces.
 *
 * <p>Los cierres de cada valor se guardan en memoria y se vuelven a pedir como mucho una vez cada 12 horas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InvestmentEvolutionService {

    private static final Duration HISTORY_TTL = Duration.ofHours(12);

    private final CryptoEvolutionService cryptoEvolution;
    private final InvestmentAssetService assetService;
    private final InvestmentAssetRepository assetRepository;
    private final MarketPriceClient marketClient;
    private final ExchangeRateService exchangeRateService;

    /** Cierres guardados por simbolo de Yahoo. */
    private final Map<String, Cached> history = new ConcurrentHashMap<>();

    private record Cached(NavigableMap<LocalDate, BigDecimal> closes, Instant at) {
        boolean isFresh() {
            return Duration.between(at, Instant.now()).compareTo(HISTORY_TTL) < 0;
        }
    }

    @Transactional(readOnly = true)
    public CryptoEvolutionResponse evolution(int days, String currency) {
        int span = Math.clamp(days, 2, CryptoEvolutionService.MAX_DAYS);
        String target = currency != null ? currency : exchangeRateService.getBaseCurrency();
        CryptoEvolutionResponse crypto = cryptoEvolution.evolution(span, target);

        LocalDate today = LocalDate.now();
        LocalDate first = today.minusDays(span - 1L);
        CurrencyConverter converter = exchangeRateService.converter();
        Function<LocalDate, List<InvestmentHoldingResponse>> timeline = assetService.holdingsTimeline(target);
        Map<Long, InvestmentAsset> assets = assetRepository.findAll().stream()
                .collect(Collectors.toMap(InvestmentAsset::getId, a -> a));

        // Solo hace falta el historico de los valores con alguna operacion
        List<InvestmentAsset> used = timeline.apply(today).stream()
                .filter(h -> h.totalInvested().signum() != 0 || h.quantity().signum() != 0)
                .map(h -> assets.get(h.assetId()))
                .filter(java.util.Objects::nonNull)
                .toList();
        Set<String> withoutHistory = new LinkedHashSet<>(crypto.withoutHistory());
        Map<Long, NavigableMap<LocalDate, BigDecimal>> closes = new java.util.HashMap<>();
        for (InvestmentAsset a : used) {
            NavigableMap<LocalDate, BigDecimal> c = a.getPriceSymbol() == null ? null : closes(a, today.minusDays(CryptoEvolutionService.MAX_DAYS + 7L));
            if (c == null || c.isEmpty()) {
                withoutHistory.add(a.getSymbol());
            } else {
                closes.put(a.getId(), c);
            }
        }

        Map<LocalDate, CryptoEvolutionResponse.Point> cryptoByDay = crypto.points().stream()
                .collect(Collectors.toMap(CryptoEvolutionResponse.Point::date, p -> p, (a, b) -> a, TreeMap::new));
        List<CryptoEvolutionResponse.Point> points = new ArrayList<>();
        for (LocalDate d = first; !d.isAfter(today); d = d.plusDays(1)) {
            CryptoEvolutionResponse.Point c = cryptoByDay.get(d);
            BigDecimal value = c != null ? c.value() : BigDecimal.ZERO;
            BigDecimal contributed = c != null ? c.contributed() : BigDecimal.ZERO;
            BigDecimal withdrawn = c != null ? c.withdrawn() : BigDecimal.ZERO;
            if (!used.isEmpty()) {
                for (InvestmentHoldingResponse h : timeline.apply(d)) {
                    contributed = contributed.add(h.totalInvested());
                    withdrawn = withdrawn.add(h.totalSoldProceeds());
                    if (h.quantity().signum() > 0) {
                        value = value.add(valueOn(d, today, h.quantity(), assets.get(h.assetId()), closes.get(h.assetId()), target, converter));
                    }
                }
            }
            points.add(new CryptoEvolutionResponse.Point(d, value.setScale(2, RoundingMode.HALF_UP),
                    contributed.setScale(2, RoundingMode.HALF_UP), withdrawn.setScale(2, RoundingMode.HALF_UP)));
        }
        return new CryptoEvolutionResponse(target, points, List.copyOf(withoutHistory));
    }

    /** Valor de unos titulos un dia: con su cierre de ese dia (o el ultimo anterior); hoy y sin historico, con el precio actual. */
    private static BigDecimal valueOn(LocalDate day, LocalDate today, BigDecimal quantity, InvestmentAsset asset,
                                      NavigableMap<LocalDate, BigDecimal> closes, String target, CurrencyConverter converter) {
        if (asset == null) {
            return BigDecimal.ZERO;
        }
        Map.Entry<LocalDate, BigDecimal> close = closes == null ? null : closes.floorEntry(day);
        BigDecimal price = day.isBefore(today) && close != null ? close.getValue()
                : asset.getCurrentPrice() != null ? asset.getCurrentPrice()
                : close != null ? close.getValue() : null;
        if (price == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal value = quantity.multiply(price);
        return asset.getCurrency().equals(target) ? value : converter.convert(value, asset.getCurrency(), target, day);
    }

    /** Cierres de un valor desde {@code from}: los guardados si son recientes; si no, se piden a Yahoo. */
    private NavigableMap<LocalDate, BigDecimal> closes(InvestmentAsset asset, LocalDate from) {
        String symbol = asset.getPriceSymbol();
        Cached cached = history.get(symbol);
        if (cached != null && cached.isFresh()) {
            return cached.closes();
        }
        try {
            NavigableMap<LocalDate, BigDecimal> c = marketClient.dailyCloses(symbol, from, asset.isMinorUnits());
            history.put(symbol, new Cached(c, Instant.now()));
            return c;
        } catch (ExternalServiceException e) {
            log.warn("No se pudo leer el historico de {}: {}", symbol, e.getMessage());
            return cached != null ? cached.closes() : null;
        }
    }

    /** Cierre de un valor en un dia concreto (o el ultimo anterior), para las operaciones recurrentes atrasadas. */
    public BigDecimal closeOn(InvestmentAsset asset, LocalDate day) {
        if (asset.getPriceSymbol() == null) {
            return null;
        }
        NavigableMap<LocalDate, BigDecimal> c = closes(asset, LocalDate.now().minusDays(CryptoEvolutionService.MAX_DAYS + 7L));
        Map.Entry<LocalDate, BigDecimal> entry = c == null ? null : c.floorEntry(day);
        return entry == null ? null : entry.getValue();
    }
}
