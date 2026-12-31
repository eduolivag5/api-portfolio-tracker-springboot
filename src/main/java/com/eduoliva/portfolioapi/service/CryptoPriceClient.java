package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.exception.ExternalServiceException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Cliente de la API propia de precios (proyecto "CoinMarketCap API"), que reenvia las respuestas de CoinMarketCap.
 * Su URL base se configura con {@code app.crypto-prices.url}.
 */
@Component
public class CryptoPriceClient {

    private final RestClient rest;
    private final String baseUrl;

    public CryptoPriceClient(@Value("${app.crypto-prices.url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        // Si esta desplegada en un plan gratuito (Render) puede tardar casi un minuto en despertar
        factory.setReadTimeout(Duration.ofSeconds(70));
        this.rest = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.baseUrl = baseUrl;
    }

    /** Ranking por capitalizacion, con el precio en {@code currency}. */
    public List<Coin> listings(int limit, String currency) {
        Listing body = get(Listing.class, "/listings?start=1&limit={limit}&convert={currency}", limit, currency);
        return body == null || body.data() == null ? List.of() : body.data();
    }

    /**
     * Monedas activas con ese simbolo exacto (sin precio). Vacia si no existe: CoinMarketCap responde 400
     * ("Invalid value for symbol") cuando el simbolo no corresponde a ninguna moneda.
     */
    public List<Coin> findBySymbol(String symbol) {
        Listing body;
        try {
            body = rest.get().uri("/crypto/map?symbol={symbol}", symbol).retrieve().body(Listing.class);
        } catch (HttpClientErrorException e) {
            return List.of();
        } catch (RestClientException e) {
            throw new ExternalServiceException("El servicio de precios de criptomonedas (" + baseUrl + ") no responde o ha dado error", e);
        }
        return body == null || body.data() == null ? List.of() : body.data();
    }

    /** Cotizaciones por id de CoinMarketCap, con el precio en {@code currency}. Clave: id. */
    public Map<String, Coin> quotes(Collection<String> ids, String currency) {
        Quotes body = get(Quotes.class, "/crypto/quotes/id?id={ids}&convert={currency}", String.join(",", ids), currency);
        return body == null || body.data() == null ? Map.of() : body.data();
    }

    /**
     * Precio de cierre de cada dia entre {@code from} y {@code to} (incluidos) de varias monedas a la vez, por id de
     * CoinMarketCap, en {@code currency}. CoinMarketCap da el precio a las 00:00 UTC de cada dia: ese es el cierre del
     * dia anterior. Clave: id; dentro, fecha -> precio.
     */
    public Map<String, Map<LocalDate, BigDecimal>> dailyCloses(Collection<String> ids, LocalDate from, LocalDate to, String currency) {
        Historical body = get(Historical.class,
                "/crypto/quotes/historical?id={ids}&time_start={from}&time_end={to}&interval=daily&convert={currency}",
                String.join(",", ids), from.plusDays(1), to.plusDays(1), currency);
        Map<String, Map<LocalDate, BigDecimal>> result = new HashMap<>();
        if (body == null || body.data() == null) {
            return result;
        }
        body.data().forEach((id, coin) -> {
            Map<LocalDate, BigDecimal> closes = new TreeMap<>();
            if (coin != null && coin.quotes() != null) {
                for (HistoricalQuote q : coin.quotes()) {
                    Quote quote = q.quote() == null ? null : q.quote().get(currency);
                    if (q.timestamp() != null && quote != null && quote.price() != null) {
                        LocalDate day = Instant.parse(q.timestamp()).atZone(ZoneOffset.UTC).toLocalDate().minusDays(1);
                        closes.put(day, quote.price());
                    }
                }
            }
            result.put(id, closes);
        });
        return result;
    }

    private <T> T get(Class<T> type, String uri, Object... variables) {
        try {
            return rest.get().uri(uri, variables).retrieve().body(type);
        } catch (RestClientException e) {
            throw new ExternalServiceException("El servicio de precios de criptomonedas (" + baseUrl + ") no responde o ha dado error", e);
        }
    }

    // ---------- Respuestas de CoinMarketCap (solo los campos que se usan) ----------

    public record Listing(List<Coin> data) {
    }

    public record Quotes(Map<String, Coin> data) {
    }

    public record Historical(Map<String, HistoricalCoin> data) {
    }

    public record HistoricalCoin(List<HistoricalQuote> quotes) {
    }

    public record HistoricalQuote(String timestamp, Map<String, Quote> quote) {
    }

    /** {@code rank} viene en /crypto/map y {@code cmcRank} en listados y cotizaciones. */
    public record Coin(long id, String name, String symbol, Integer rank,
                       @JsonProperty("cmc_rank") Integer cmcRank, Map<String, Quote> quote) {

        public Integer ranking() {
            return cmcRank != null ? cmcRank : rank;
        }

        public Quote quoteIn(String currency) {
            return quote == null ? null : quote.get(currency);
        }
    }

    public record Quote(BigDecimal price, @JsonProperty("percent_change_24h") BigDecimal percentChange24h) {
    }
}
