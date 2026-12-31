package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CryptoMarketCoinResponse;
import com.eduoliva.portfolioapi.dto.CryptoPriceRefreshResponse;
import com.eduoliva.portfolioapi.entity.CryptoAsset;
import com.eduoliva.portfolioapi.exception.ExternalServiceException;
import com.eduoliva.portfolioapi.repository.CryptoAssetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Busqueda de criptomonedas y precios en tiempo real a traves de la API de precios (CoinMarketCap).
 * Las respuestas se guardan unos minutos para no gastar creditos de CoinMarketCap en cada visita.
 */
@Service
@Transactional
public class CryptoPriceService {

    private static final Logger log = LoggerFactory.getLogger(CryptoPriceService.class);

    /** Monedas del ranking en las que se busca por nombre. */
    private static final int LISTING_SIZE = 200;
    private static final int MAX_RESULTS = 20;
    private static final Duration LISTING_TTL = Duration.ofMinutes(10);
    /** Lo que se reutiliza una consulta de precios: la pagina de cripto los pide cada 2 min (asi cada peticion trae precios nuevos). */
    private static final Duration QUOTES_TTL = Duration.ofSeconds(100);

    private final CryptoPriceClient client;
    private final CryptoAssetRepository assetRepository;
    private final String priceCurrency;
    private final ExchangeRateUpdater rateUpdater;

    private final Map<String, Cached<List<CryptoPriceClient.Coin>>> listings = new ConcurrentHashMap<>();
    private volatile Cached<CryptoPriceRefreshResponse> lastRefresh;

    public CryptoPriceService(CryptoPriceClient client, CryptoAssetRepository assetRepository,
                              ExchangeRateUpdater rateUpdater,
                              @Value("${app.crypto-prices.currency:USD}") String priceCurrency) {
        this.client = client;
        this.assetRepository = assetRepository;
        this.rateUpdater = rateUpdater;
        this.priceCurrency = priceCurrency;
    }

    // ---------- Busqueda ----------

    /**
     * Busca por simbolo o nombre entre las {@value #LISTING_SIZE} primeras monedas por capitalizacion.
     * Si no hay coincidencias, prueba con el simbolo exacto en todo el mercado (sin precio).
     */
    @Transactional(readOnly = true)
    public List<CryptoMarketCoinResponse> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<CryptoPriceClient.Coin> top = listing(priceCurrency);

        List<CryptoMarketCoinResponse> found = top.stream()
                .filter(c -> q.isEmpty() || matches(c, q))
                .sorted(Comparator.comparing((CryptoPriceClient.Coin c) -> !c.symbol().equalsIgnoreCase(q))
                        .thenComparing(c -> c.ranking() == null ? Integer.MAX_VALUE : c.ranking()))
                .limit(MAX_RESULTS)
                .map(c -> toResponse(c, priceCurrency))
                .toList();
        if (!found.isEmpty() || !q.matches("[a-z0-9]{1,20}")) {
            return found;
        }
        // Un simbolo que no existe (p. ej. a medio escribir) no es un error: simplemente no hay resultados.
        // La API de precios puede devolver ese caso como 400 o como 500, segun como reenvie el error de CoinMarketCap
        List<CryptoPriceClient.Coin> bySymbol;
        try {
            bySymbol = client.findBySymbol(q.toUpperCase(Locale.ROOT));
        } catch (ExternalServiceException e) {
            log.debug("Busqueda por simbolo exacto '{}' sin resultados: {}", q, e.getMessage());
            return List.of();
        }
        return bySymbol.stream()
                .sorted(Comparator.comparing(c -> c.ranking() == null ? Integer.MAX_VALUE : c.ranking()))
                .limit(MAX_RESULTS)
                .map(c -> toResponse(c, priceCurrency))
                .toList();
    }

    private boolean matches(CryptoPriceClient.Coin c, String q) {
        return c.symbol().toLowerCase(Locale.ROOT).startsWith(q) || c.name().toLowerCase(Locale.ROOT).contains(q);
    }

    private List<CryptoPriceClient.Coin> listing(String currency) {
        Cached<List<CryptoPriceClient.Coin>> cached = listings.get(currency);
        if (cached != null && cached.isFresh(LISTING_TTL)) {
            return cached.value();
        }
        List<CryptoPriceClient.Coin> coins = client.listings(LISTING_SIZE, currency);
        listings.put(currency, new Cached<>(coins, Instant.now(), ""));
        return coins;
    }

    private CryptoMarketCoinResponse toResponse(CryptoPriceClient.Coin c, String currency) {
        String id = String.valueOf(c.id());
        CryptoPriceClient.Quote quote = c.quoteIn(currency);
        return new CryptoMarketCoinResponse(id, c.symbol(), c.name(), c.ranking(),
                quote == null ? null : quote.price(), quote == null ? null : quote.percentChange24h(),
                currency, CryptoMarketCoinResponse.logoUrl(id));
    }

    // ---------- Actualizacion de precios ----------

    /**
     * Pide el precio actual (en {@code app.crypto-prices.currency}, USD) de los criptoactivos enlazados con
     * CoinMarketCap ({@code externalId} numerico) y lo guarda; su moneda del precio pasa a ser esa.
     * Con {@code force = false}, si se consulto hace menos de 100 segundos se devuelve lo mismo.
     */
    public CryptoPriceRefreshResponse refresh(boolean force) {
        List<CryptoAsset> assets = assetRepository.findAllByOrderBySymbolAsc();
        List<CryptoAsset> linked = assets.stream().filter(CryptoPriceService::isLinked).toList();
        List<String> notLinked = assets.stream().filter(a -> !isLinked(a)).map(CryptoAsset::getSymbol).toList();

        String key = linked.stream().map(a -> a.getId() + ":" + a.getExternalId()).collect(Collectors.joining(","));
        Cached<CryptoPriceRefreshResponse> cached = lastRefresh;
        if (!force && cached != null && cached.key().equals(key) && cached.isFresh(QUOTES_TTL)) {
            return cached.value();
        }

        Instant now = Instant.now();
        List<CryptoPriceRefreshResponse.Quote> quotes = new ArrayList<>();
        if (!linked.isEmpty()) {
            // Para pasar los precios a la moneda base hace falta el tipo de cambio de hoy
            rateUpdater.ensure(priceCurrency, LocalDate.now());
            Map<String, CryptoPriceClient.Coin> coins = client.quotes(linked.stream().map(CryptoAsset::getExternalId).distinct().toList(), priceCurrency);
            Map<String, CryptoPriceClient.Coin> ranking = null;
            for (CryptoAsset asset : linked) {
                CryptoPriceClient.Coin coin = coins.get(asset.getExternalId());
                CryptoPriceClient.Quote quote = coin == null ? null : coin.quoteIn(priceCurrency);
                if (quote == null || quote.price() == null) {
                    // Si la API de precios devuelve la cotizacion en otra moneda (versiones sin el parametro convert),
                    // se usa el precio del ranking, que si viene en la moneda pedida
                    if (ranking == null) {
                        ranking = listing(priceCurrency).stream()
                                .collect(Collectors.toMap(c -> String.valueOf(c.id()), c -> c, (a, b) -> a));
                    }
                    CryptoPriceClient.Coin ranked = ranking.get(asset.getExternalId());
                    quote = ranked == null ? null : ranked.quoteIn(priceCurrency);
                }
                if (quote == null || quote.price() == null) {
                    continue;
                }
                asset.setCurrentPrice(quote.price());
                asset.setPriceCurrency(priceCurrency);
                asset.setPriceUpdatedAt(now);
                quotes.add(new CryptoPriceRefreshResponse.Quote(asset.getId(), asset.getSymbol(), quote.price(),
                        quote.percentChange24h(), priceCurrency));
            }
        }

        CryptoPriceRefreshResponse response = new CryptoPriceRefreshResponse(quotes, notLinked, now);
        lastRefresh = new Cached<>(response, now, key);
        return response;
    }

    private static boolean isLinked(CryptoAsset asset) {
        return asset.getExternalId() != null && asset.getExternalId().matches("\\d+");
    }

    private record Cached<T>(T value, Instant at, String key) {
        boolean isFresh(Duration ttl) {
            return at.plus(ttl).isAfter(Instant.now());
        }
    }
}
