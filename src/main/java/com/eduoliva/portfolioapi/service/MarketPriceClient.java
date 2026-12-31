package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import com.eduoliva.portfolioapi.exception.ExternalServiceException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Precios de acciones, ETF y fondos desde Yahoo Finance (sin clave): busqueda por nombre, ticker o ISIN, precio
 * actual con su variacion del dia y cierres diarios. Su URL base se configura con {@code app.market-prices.url}.
 *
 * <p>Algunas bolsas cotizan en la fraccion de su moneda (Londres en peniques, "GBp"): aqui se pasa siempre a la
 * moneda entera (GBP), para que los importes cuadren con los tipos de cambio.
 */
@Component
public class MarketPriceClient {

    /** Monedas que Yahoo da en centimos: su moneda entera. */
    private static final Map<String, String> MINOR_UNITS = Map.of("GBp", "GBP", "GBX", "GBP", "ZAc", "ZAR", "ILA", "ILS");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** Simbolos por peticion al pedir varios precios a la vez. */
    private static final int BATCH = 20;

    private final RestClient rest;
    private final String baseUrl;

    public MarketPriceClient(@Value("${app.market-prices.url:https://query2.finance.yahoo.com}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(20));
        // La API se identifica como lo que es (no se hace pasar por un navegador)
        this.rest = RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                .defaultHeader("User-Agent", "portfolio-api/1.0")
                .build();
        this.baseUrl = baseUrl;
    }

    /** Valor encontrado al buscar. */
    public record SearchResult(String symbol, String name, InvestmentAssetType type, String exchange) {
    }

    /** Precio actual de un valor, en su moneda (ya en unidades enteras). */
    public record Quote(String symbol, String name, InvestmentAssetType type, String currency, boolean minorUnits,
                        BigDecimal price, BigDecimal changePercent) {
    }

    /** Precio y variacion del dia, tal como los da Yahoo (en centimos si el valor cotiza en ellos). */
    public record Spark(BigDecimal price, BigDecimal changePercent) {
    }

    /** Acciones, ETF y fondos que coinciden con el texto (nombre, ticker o ISIN). */
    public List<SearchResult> search(String query) {
        SearchBody body = get(SearchBody.class, "/v1/finance/search?q={q}&quotesCount=15&newsCount=0&listsCount=0", query);
        List<SearchResult> result = new ArrayList<>();
        if (body == null || body.quotes() == null) {
            return result;
        }
        for (SearchQuote q : body.quotes()) {
            InvestmentAssetType type = typeOf(q.quoteType());
            if (q.symbol() == null || type == null) {
                continue;
            }
            String name = q.longname() != null ? q.longname() : q.shortname() != null ? q.shortname() : q.symbol();
            result.add(new SearchResult(q.symbol(), name, type, q.exchDisp() != null ? q.exchDisp() : q.exchange()));
        }
        return result;
    }

    /** Precio actual, moneda, nombre y tipo de un valor. Vacio si Yahoo no lo conoce. */
    public java.util.Optional<Quote> quote(String symbol) {
        ChartBody body;
        try {
            body = rest.get().uri("/v8/finance/chart/{symbol}?range=5d&interval=1d", symbol).retrieve().body(ChartBody.class);
        } catch (HttpClientErrorException e) {
            return java.util.Optional.empty();
        } catch (RestClientException e) {
            throw unavailable(e);
        }
        ChartResult r = first(body);
        if (r == null || r.meta() == null || r.meta().regularMarketPrice() == null || r.meta().currency() == null) {
            return java.util.Optional.empty();
        }
        Meta m = r.meta();
        boolean minor = MINOR_UNITS.containsKey(m.currency());
        String currency = MINOR_UNITS.getOrDefault(m.currency(), m.currency());
        BigDecimal price = minor ? m.regularMarketPrice().divide(HUNDRED, 10, RoundingMode.HALF_UP) : m.regularMarketPrice();
        BigDecimal change = m.regularMarketChangePercent() != null ? m.regularMarketChangePercent() : dayChange(r);
        String name = m.longName() != null ? m.longName() : m.shortName() != null ? m.shortName() : m.symbol();
        InvestmentAssetType type = typeOf(m.instrumentType());
        return java.util.Optional.of(new Quote(m.symbol(), name, type != null ? type : InvestmentAssetType.OTHER,
                currency, minor, price, change));
    }

    /** Precio actual y variacion del dia de varios valores (en pocas peticiones). Clave: simbolo. */
    public Map<String, Spark> prices(Collection<String> symbols) {
        Map<String, Spark> result = new HashMap<>();
        List<String> all = new ArrayList<>(symbols);
        for (int i = 0; i < all.size(); i += BATCH) {
            String joined = String.join(",", all.subList(i, Math.min(all.size(), i + BATCH)));
            Map<String, SparkSeries> body = get(SparkBody.class, "/v8/finance/spark?symbols={s}&range=5d&interval=1d", joined);
            if (body == null) {
                continue;
            }
            body.forEach((symbol, s) -> {
                BigDecimal price = s.fulldayPrice() != null ? s.fulldayPrice() : lastNonNull(s.close());
                if (price != null) {
                    result.put(symbol, new Spark(price, s.fulldayChangePercent()));
                }
            });
        }
        return result;
    }

    /**
     * Cierre de cada dia de cotizacion desde {@code from} hasta hoy, en la moneda del valor (unidades enteras si
     * {@code minorUnits}). Los dias sin cotizacion (fines de semana, festivos) no aparecen.
     */
    public NavigableMap<LocalDate, BigDecimal> dailyCloses(String symbol, LocalDate from, boolean minorUnits) {
        long start = from.atStartOfDay(ZoneOffset.UTC).toEpochSecond();
        long end = Instant.now().getEpochSecond();
        ChartBody body = get(ChartBody.class, "/v8/finance/chart/{symbol}?period1={p1}&period2={p2}&interval=1d", symbol, start, end);
        NavigableMap<LocalDate, BigDecimal> closes = new TreeMap<>();
        ChartResult r = first(body);
        if (r == null || r.timestamp() == null || r.indicators() == null || r.indicators().quote() == null
                || r.indicators().quote().isEmpty()) {
            return closes;
        }
        List<BigDecimal> close = r.indicators().quote().getFirst().close();
        long offset = r.meta() != null && r.meta().gmtoffset() != null ? r.meta().gmtoffset() : 0;
        for (int i = 0; i < r.timestamp().size() && close != null && i < close.size(); i++) {
            BigDecimal c = close.get(i);
            if (c == null) {
                continue;
            }
            // El dia en la hora de la bolsa (una sesion de Nueva York empieza a las 14:30 UTC)
            LocalDate day = Instant.ofEpochSecond(r.timestamp().get(i) + offset).atZone(ZoneOffset.UTC).toLocalDate();
            closes.put(day, minorUnits ? c.divide(HUNDRED, 10, RoundingMode.HALF_UP) : c);
        }
        return closes;
    }

    /** Si Yahoo da los precios de esa moneda en centimos. */
    public static boolean isMinorUnit(String yahooCurrency) {
        return MINOR_UNITS.containsKey(yahooCurrency);
    }

    private static InvestmentAssetType typeOf(String yahooType) {
        if (yahooType == null) {
            return null;
        }
        return switch (yahooType.toUpperCase(java.util.Locale.ROOT)) {
            case "EQUITY" -> InvestmentAssetType.STOCK;
            case "ETF" -> InvestmentAssetType.ETF;
            case "MUTUALFUND" -> InvestmentAssetType.MUTUAL_FUND;
            default -> null;
        };
    }

    /** Variacion entre los dos ultimos cierres. */
    private static BigDecimal dayChange(ChartResult r) {
        if (r.indicators() == null || r.indicators().quote() == null || r.indicators().quote().isEmpty()) {
            return null;
        }
        List<BigDecimal> closes = r.indicators().quote().getFirst().close();
        if (closes == null) {
            return null;
        }
        List<BigDecimal> known = closes.stream().filter(java.util.Objects::nonNull).toList();
        if (known.size() < 2 || known.get(known.size() - 2).signum() == 0) {
            return null;
        }
        BigDecimal last = known.getLast();
        BigDecimal previous = known.get(known.size() - 2);
        return last.subtract(previous).multiply(HUNDRED).divide(previous, 6, RoundingMode.HALF_UP);
    }

    private static BigDecimal lastNonNull(List<BigDecimal> values) {
        if (values == null) {
            return null;
        }
        for (int i = values.size() - 1; i >= 0; i--) {
            if (values.get(i) != null) {
                return values.get(i);
            }
        }
        return null;
    }

    private static ChartResult first(ChartBody body) {
        return body == null || body.chart() == null || body.chart().result() == null || body.chart().result().isEmpty()
                ? null : body.chart().result().getFirst();
    }

    private <T> T get(Class<T> type, String uri, Object... variables) {
        try {
            return rest.get().uri(uri, variables).retrieve().body(type);
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    private ExternalServiceException unavailable(Exception e) {
        return new ExternalServiceException("El servicio de precios de acciones y fondos (" + baseUrl + ") no responde o ha dado error", e);
    }

    // ---------- Respuestas de Yahoo (solo los campos que se usan) ----------

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SearchBody(List<SearchQuote> quotes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SearchQuote(String symbol, String shortname, String longname, String quoteType, String exchange, String exchDisp) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChartBody(Chart chart) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Chart(List<ChartResult> result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChartResult(Meta meta, List<Long> timestamp, Indicators indicators) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Meta(String symbol, String currency, String instrumentType, String longName, String shortName,
                BigDecimal regularMarketPrice, BigDecimal regularMarketChangePercent, Long gmtoffset) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Indicators(List<QuoteSeries> quote) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record QuoteSeries(List<BigDecimal> close) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SparkSeries(BigDecimal fulldayPrice, BigDecimal fulldayChangePercent, List<BigDecimal> close) {
    }

    /** La respuesta de spark es un objeto con un campo por simbolo. */
    static class SparkBody extends HashMap<String, SparkSeries> {
    }
}
