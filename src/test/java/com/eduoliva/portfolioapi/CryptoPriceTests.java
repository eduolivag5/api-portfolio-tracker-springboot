package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.CryptoAssetRequest;
import com.eduoliva.portfolioapi.dto.CryptoMarketCoinResponse;
import com.eduoliva.portfolioapi.dto.CryptoPriceRefreshResponse;
import com.eduoliva.portfolioapi.exception.ExternalServiceException;
import com.eduoliva.portfolioapi.service.CryptoAssetService;
import com.eduoliva.portfolioapi.service.CryptoPriceClient;
import com.eduoliva.portfolioapi.service.CryptoPriceClient.Coin;
import com.eduoliva.portfolioapi.service.CryptoPriceClient.Quote;
import com.eduoliva.portfolioapi.service.CryptoPriceService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Busqueda de criptomonedas y actualizacion de precios con la API de precios (CoinMarketCap). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
// El servicio guarda en memoria el ranking y la ultima consulta: cada test parte de cero
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CryptoPriceTests {

    @MockitoBean CryptoPriceClient client;
    @Autowired CryptoPriceService prices;
    @Autowired CryptoAssetService assets;

    private static Coin coin(long id, String symbol, String name, int rank, String price, String change) {
        return new Coin(id, name, symbol, null, rank, price == null ? null : Map.of("USD", new Quote(new BigDecimal(price), new BigDecimal(change))));
    }

    @Test
    void refreshUpdatesLinkedAssetsAndReusesRecentResult() {
        Long btc = assets.create(new CryptoAssetRequest("BTC", "Bitcoin", "1", null, null, null)).id();
        assets.create(new CryptoAssetRequest("ETH", "Ethereum", "1027", null, null, null));
        assets.create(new CryptoAssetRequest("XYZ", "Sin enlazar", null, null, null, null));
        when(client.quotes(any(), eq("USD"))).thenReturn(Map.of(
                "1", coin(1, "BTC", "Bitcoin", 1, "85000.50", "-1.5"),
                "1027", coin(1027, "ETH", "Ethereum", 2, "3000", "2.25")));

        CryptoPriceRefreshResponse result = prices.refresh(true);

        assertThat(result.quotes()).extracting(CryptoPriceRefreshResponse.Quote::symbol).containsExactly("BTC", "ETH");
        assertThat(result.notLinked()).containsExactly("XYZ");
        assertThat(assets.findById(btc).currentPrice()).isEqualByComparingTo("85000.50");
        assertThat(assets.findById(btc).priceCurrency()).isEqualTo("USD");
        assertThat(assets.findById(btc).priceUpdatedAt()).isNotNull();

        // Una segunda consulta inmediata no vuelve a llamar al servicio
        assertThat(prices.refresh(false).quotes()).hasSize(2);
        verify(client, times(1)).quotes(any(), eq("USD"));
    }

    @Test
    void targetPriceIsSavedWithItsCurrencyAndCanBeRemoved() {
        Long btc = assets.create(new CryptoAssetRequest("BTC", "Bitcoin", "1", null, null, null)).id();

        var withTarget = assets.updateTargetPrice(btc, new BigDecimal("150000"), "EUR");
        assertThat(withTarget.targetPrice()).isEqualByComparingTo("150000");
        assertThat(withTarget.targetPriceCurrency()).isEqualTo("EUR");
        // Sin moneda, la del precio actual (USD)
        assertThat(assets.updateTargetPrice(btc, new BigDecimal("2"), null).targetPriceCurrency()).isEqualTo("USD");

        var removed = assets.updateTargetPrice(btc, null, "EUR");
        assertThat(removed.targetPrice()).isNull();
        assertThat(removed.targetPriceCurrency()).isNull();
    }

    @Test
    void coinsCanBeMarkedAsFavorite() {
        Long btc = assets.create(new CryptoAssetRequest("BTC", "Bitcoin", "1", null, null, null)).id();
        assertThat(assets.findById(btc).favorite()).isFalse();

        assertThat(assets.updateFavorite(btc, true).favorite()).isTrue();
        assertThat(assets.findAll()).filteredOn(a -> a.id().equals(btc)).singleElement().satisfies(a -> assertThat(a.favorite()).isTrue());
        assertThat(assets.updateFavorite(btc, false).favorite()).isFalse();
    }

    @Test
    void usesRankingPriceWhenQuoteComesInAnotherCurrency() {
        Long sol = assets.create(new CryptoAssetRequest("SOL", "Solana", "5426", null, null, null)).id();
        when(client.quotes(any(), eq("USD"))).thenReturn(Map.of(
                "5426", new Coin(5426, "Solana", "SOL", null, 5, Map.of("EUR", new Quote(new BigDecimal("150"), BigDecimal.ONE)))));
        when(client.listings(anyInt(), eq("USD"))).thenReturn(List.of(coin(5426, "SOL", "Solana", 5, "130", "1")));

        assertThat(prices.refresh(true).quotes()).hasSize(1);
        assertThat(assets.findById(sol).currentPrice()).isEqualByComparingTo("130");
    }

    @Test
    void searchesByNameOrSymbolAndFallsBackToExactSymbol() {
        when(client.listings(anyInt(), eq("USD"))).thenReturn(List.of(
                coin(1, "BTC", "Bitcoin", 1, "85000", "1"),
                coin(1027, "ETH", "Ethereum", 2, "3000", "1"),
                coin(3717, "WBTC", "Wrapped Bitcoin", 15, "84900", "1")));
        when(client.findBySymbol("RARECOIN")).thenReturn(List.of(new Coin(99999, "Rare Coin", "RARECOIN", 4200, null, null)));

        assertThat(prices.search("bitcoin")).extracting(CryptoMarketCoinResponse::symbol).containsExactly("BTC", "WBTC");
        assertThat(prices.search("eth")).extracting(CryptoMarketCoinResponse::symbol).containsExactly("ETH");

        CryptoMarketCoinResponse rare = prices.search("rarecoin").getFirst();
        assertThat(rare.cmcId()).isEqualTo("99999");
        assertThat(rare.rank()).isEqualTo(4200);
        assertThat(rare.price()).isNull();
        assertThat(rare.logoUrl()).isEqualTo("https://s2.coinmarketcap.com/static/img/coins/64x64/99999.png");
    }

    /** Un simbolo incompleto o que no existe no da error: simplemente no hay resultados. */
    @Test
    void unknownSymbolReturnsNoResults() throws IOException {
        when(client.listings(anyInt(), eq("USD"))).thenReturn(List.of(coin(1, "BTC", "Bitcoin", 1, "85000", "1")));
        when(client.findBySymbol("PEP")).thenThrow(new ExternalServiceException("500 de la API de precios", null));
        assertThat(prices.search("pep")).isEmpty();

        // CoinMarketCap responde 400 ("Invalid value for symbol") si el simbolo no existe
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/api/v1/crypto/map", exchange -> {
            byte[] body = "{\"status\":{\"error_code\":400,\"error_message\":\"Invalid value for \\\"symbol\\\": \\\"PEP\\\"\"}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(400, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        try {
            CryptoPriceClient real = new CryptoPriceClient("http://localhost:" + server.getAddress().getPort() + "/api/v1");
            assertThat(real.findBySymbol("PEP")).isEmpty();
        } finally {
            server.stop(0);
        }
    }

    /** El cliente real contra un servidor local que responde como la API de precios (formato de CoinMarketCap). */
    @Test
    void clientReadsCoinMarketCapResponses() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        respond(server, "/api/v1/listings", """
                {"status":{"error_code":0},"data":[{"id":1,"name":"Bitcoin","symbol":"BTC","slug":"bitcoin","cmc_rank":1,
                 "quote":{"EUR":{"price":85000.12,"percent_change_24h":-1.5,"last_updated":"2026-12-25T10:00:00.000Z"}}}]}""");
        respond(server, "/api/v1/crypto/map", """
                {"data":[{"id":1,"rank":1,"name":"Bitcoin","symbol":"BTC","slug":"bitcoin","is_active":1,"platform":null}]}""");
        respond(server, "/api/v1/crypto/quotes/id", """
                {"data":{"1":{"id":1,"name":"Bitcoin","symbol":"BTC","cmc_rank":1,"tags":[],
                 "quote":{"EUR":{"price":85000.12,"percent_change_24h":-1.5}}}}}""");
        respond(server, "/api/v1/crypto/quotes/historical", """
                {"status":{"error_code":0},"data":{"1":{"id":1,"name":"Bitcoin","symbol":"BTC","quotes":[
                 {"timestamp":"2026-12-26T00:00:00.000Z","quote":{"USD":{"price":95000.5}}},
                 {"timestamp":"2026-12-27T00:00:00.000Z","quote":{"USD":{"price":96000.25}}}]}}}""");
        server.start();
        try {
            CryptoPriceClient real = new CryptoPriceClient("http://localhost:" + server.getAddress().getPort() + "/api/v1");

            // El precio de las 00:00 UTC es el cierre del dia anterior
            Map<java.time.LocalDate, BigDecimal> closes = real.dailyCloses(List.of("1"),
                    java.time.LocalDate.of(2026, 12, 25), java.time.LocalDate.of(2026, 12, 26), "USD").get("1");
            assertThat(closes).containsOnlyKeys(java.time.LocalDate.of(2026, 12, 25), java.time.LocalDate.of(2026, 12, 26));
            assertThat(closes.get(java.time.LocalDate.of(2026, 12, 25))).isEqualByComparingTo("95000.5");

            Coin listed = real.listings(200, "EUR").getFirst();
            assertThat(listed.ranking()).isEqualTo(1);
            assertThat(listed.quoteIn("EUR").price()).isEqualByComparingTo("85000.12");
            assertThat(listed.quoteIn("EUR").percentChange24h()).isEqualByComparingTo("-1.5");

            assertThat(real.findBySymbol("BTC").getFirst().ranking()).isEqualTo(1);
            assertThat(real.quotes(List.of("1"), "EUR").get("1").quoteIn("EUR").price()).isEqualByComparingTo("85000.12");
        } finally {
            server.stop(0);
        }

        // Servicio caido: error propio (502), no una excepcion de HTTP
        CryptoPriceClient down = new CryptoPriceClient("http://localhost:" + server.getAddress().getPort() + "/api/v1");
        assertThatThrownBy(() -> down.listings(10, "EUR")).isInstanceOf(ExternalServiceException.class);
    }

    private static void respond(HttpServer server, String path, String json) {
        server.createContext(path, exchange -> {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
    }
}
