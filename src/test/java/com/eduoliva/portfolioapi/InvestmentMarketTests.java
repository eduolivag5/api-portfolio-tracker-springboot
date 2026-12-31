package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.CryptoEvolutionResponse;
import com.eduoliva.portfolioapi.dto.InvestmentAssetResponse;
import com.eduoliva.portfolioapi.dto.InvestmentHoldingResponse;
import com.eduoliva.portfolioapi.dto.InvestmentTransactionRequest;
import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import com.eduoliva.portfolioapi.entity.enums.InvestmentTransactionType;
import com.eduoliva.portfolioapi.service.CryptoPriceClient;
import com.eduoliva.portfolioapi.service.ExchangeRateService;
import com.eduoliva.portfolioapi.service.InvestmentAssetService;
import com.eduoliva.portfolioapi.service.InvestmentEvolutionService;
import com.eduoliva.portfolioapi.service.InvestmentPriceService;
import com.eduoliva.portfolioapi.service.InvestmentTransactionService;
import com.eduoliva.portfolioapi.service.MarketPriceClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** Acciones y fondos con precio de Yahoo Finance (simulado): alta, precios, posiciones en EUR y evolucion. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InvestmentMarketTests {

    private static final LocalDate TODAY = LocalDate.now();

    @MockitoBean MarketPriceClient market;
    @MockitoBean CryptoPriceClient cryptoPrices;
    @Autowired InvestmentAssetService assets;
    @Autowired InvestmentTransactionService trades;
    @Autowired InvestmentPriceService prices;
    @Autowired InvestmentEvolutionService evolution;
    @Autowired ExchangeRateService rates;

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }

    @Test
    void createsFromMarketInWholeUnitsAndRefreshesPrices() {
        when(market.quote("VOD.L")).thenReturn(Optional.of(new MarketPriceClient.Quote("VOD.L", "Vodafone Group",
                InvestmentAssetType.STOCK, "GBP", true, dec("1.264"), dec("-0.08"))));

        InvestmentAssetResponse vod = assets.createFromMarket("vod.l");
        assertThat(vod.symbol()).isEqualTo("VOD.L");
        assertThat(vod.currency()).isEqualTo("GBP");
        assertThat(vod.currentPrice()).isEqualByComparingTo("1.264");
        assertThat(vod.priceSymbol()).isEqualTo("VOD.L");
        // Si ya existe, devuelve el mismo
        assertThat(assets.createFromMarket("VOD.L").id()).isEqualTo(vod.id());

        // Yahoo da el precio en peniques: se pasa a libras
        when(market.prices(any())).thenReturn(Map.of("VOD.L", new MarketPriceClient.Spark(dec("130"), dec("1.5"))));
        assertThat(prices.refresh(true).quotes()).hasSize(1);
        InvestmentAssetResponse refreshed = assets.findById(vod.id());
        assertThat(refreshed.currentPrice()).isEqualByComparingTo("1.30");
        assertThat(refreshed.dayChangePercent()).isEqualByComparingTo("1.5");
    }

    @Test
    void holdingsInEurAndEvolutionCountsStocks() {
        // 1 USD = 0,90 EUR
        rates.save("USD", dec("0.90"), TODAY.minusDays(500));
        when(market.quote("MSFT")).thenReturn(Optional.of(new MarketPriceClient.Quote("MSFT", "Microsoft",
                InvestmentAssetType.STOCK, "USD", false, dec("200"), dec("1"))));
        Long msft = assets.createFromMarket("MSFT").id();
        trades.create(new InvestmentTransactionRequest(msft, InvestmentTransactionType.BUY, dec("2"), dec("100"), null,
                null, null, TODAY.minusDays(10), null, null));

        InvestmentHoldingResponse h = assets.holdings("EUR").stream().filter(x -> x.assetId().equals(msft)).findFirst().orElseThrow();
        assertThat(h.totalInvested()).isEqualByComparingTo("180");
        assertThat(h.currentValue()).isEqualByComparingTo("360");
        assertThat(h.totalProfitLoss()).isEqualByComparingTo("180");
        assertThat(h.averageCost()).isEqualByComparingTo("100");
        assertThat(h.priceCurrency()).isEqualTo("USD");

        TreeMap<LocalDate, BigDecimal> closes = new TreeMap<>();
        for (int i = 1; i <= 60; i++) {
            closes.put(TODAY.minusDays(i), dec("150"));
        }
        when(market.dailyCloses(eq("MSFT"), any(), anyBoolean())).thenReturn(closes);

        CryptoEvolutionResponse r = evolution.evolution(30, "EUR");
        assertThat(r.withoutHistory()).isEmpty();
        CryptoEvolutionResponse.Point bought = r.points().get(30 - 1 - 10);
        assertThat(bought.date()).isEqualTo(TODAY.minusDays(10));
        assertThat(bought.value()).isEqualByComparingTo("270");
        assertThat(bought.contributed()).isEqualByComparingTo("180");
        // Hoy, al precio actual
        assertThat(r.points().getLast().value()).isEqualByComparingTo("360");
        assertThat(r.points().getFirst().value()).isEqualByComparingTo("0");
    }
}
