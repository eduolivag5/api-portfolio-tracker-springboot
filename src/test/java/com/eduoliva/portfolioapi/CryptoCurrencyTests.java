package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.CryptoAssetRequest;
import com.eduoliva.portfolioapi.dto.CryptoHoldingResponse;
import com.eduoliva.portfolioapi.dto.CryptoTransactionRequest;
import com.eduoliva.portfolioapi.dto.ExchangeRateResponse;
import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;
import com.eduoliva.portfolioapi.exception.ExternalServiceException;
import com.eduoliva.portfolioapi.service.CryptoAssetService;
import com.eduoliva.portfolioapi.service.CryptoTransactionService;
import com.eduoliva.portfolioapi.service.ExchangeRateClient;
import com.eduoliva.portfolioapi.service.ExchangeRateService;
import com.eduoliva.portfolioapi.service.NetWorthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Criptos con precio en USD y operaciones en EUR o USD: posiciones en la moneda que se pida y patrimonio en EUR.
 * Las descargas de tipos de cambio se simulan.
 */
@SpringBootTest(properties = "app.exchange-rates.auto=true")
@ActiveProfiles("test")
@Transactional
class CryptoCurrencyTests {

    private static final LocalDate FEB = LocalDate.of(2026, 2, 2);
    private static final LocalDate JUL = LocalDate.of(2026, 7, 1);

    @MockitoBean ExchangeRateClient rateClient;
    @Autowired ExchangeRateService rates;
    @Autowired CryptoAssetService assets;
    @Autowired CryptoTransactionService trades;
    @Autowired NetWorthService netWorth;

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }

    private void buy(Long asset, String quantity, String price, String currency, LocalDate date) {
        trades.create(new CryptoTransactionRequest(asset, CryptoTransactionType.BUY, dec(quantity), dec(price), currency,
                null, null, date.atTime(12, 0), null, null, null));
    }

    @Test
    void amountsInChosenCurrencyAndPricesInUsd() {
        // 1 USD = 0,80 EUR en febrero y 0,90 EUR desde junio (tambien hoy)
        rates.save("USD", dec("0.80"), FEB);
        rates.save("USD", dec("0.90"), LocalDate.of(2026, 6, 1));
        rates.save("USD", dec("0.90"), JUL);
        rates.save("USD", dec("0.90"), LocalDate.now());
        Long btc = assets.create(new CryptoAssetRequest("BTC", "Bitcoin", null, dec("100000"), null, null)).id();

        buy(btc, "0.01", "50000", "USD", FEB); // 500 USD = 400 EUR
        buy(btc, "0.01", "45000", "EUR", JUL); // 450 EUR = 500 USD

        CryptoHoldingResponse eur = assets.holdings("EUR").getFirst();
        assertThat(eur.currency()).isEqualTo("EUR");
        assertThat(eur.priceCurrency()).isEqualTo("USD");
        assertThat(eur.totalInvested()).isEqualByComparingTo("850");
        assertThat(eur.currentPrice()).isEqualByComparingTo("100000");
        assertThat(eur.averageBuyPrice()).isEqualByComparingTo("50000");
        assertThat(eur.currentValue()).isEqualByComparingTo("1800"); // 2000 USD x 0,90
        assertThat(eur.unrealizedProfitLoss()).isEqualByComparingTo("950");

        CryptoHoldingResponse usd = assets.holdings("USD").getFirst();
        assertThat(usd.currency()).isEqualTo("USD");
        assertThat(usd.totalInvested()).isEqualByComparingTo("1000");
        assertThat(usd.currentValue()).isEqualByComparingTo("2000");
        assertThat(usd.unrealizedProfitLoss()).isEqualByComparingTo("1000");
        assertThat(assets.holdings(null).getFirst().totalInvested()).isEqualByComparingTo("1000");

        // El patrimonio va siempre en EUR
        assertThat(netWorth.current().currency()).isEqualTo("EUR");
        assertThat(netWorth.current().crypto()).isEqualByComparingTo("1800");
    }

    @Test
    void downloadsMissingRatesWithoutReplacingSavedOnes() {
        rates.save("USD", dec("0.95"), FEB);
        when(rateClient.rate(eq("USD"), eq("EUR"), any())).thenReturn(dec("0.92"));
        Long eth = assets.create(new CryptoAssetRequest("ETH", "Ethereum", null, dec("3000"), null, null)).id();

        buy(eth, "1", "2000", "USD", FEB);
        buy(eth, "1", "1800", "EUR", JUL);

        assertThat(rates.history("USD")).extracting(ExchangeRateResponse::date, r -> r.rate().stripTrailingZeros())
                .contains(org.assertj.core.groups.Tuple.tuple(FEB, dec("0.95")), org.assertj.core.groups.Tuple.tuple(JUL, dec("0.92")));
        verify(rateClient, never()).rate("USD", "EUR", FEB);

        // Si el servicio falla, la operacion se guarda igual y se usa el tipo mas cercano
        when(rateClient.rate(eq("USD"), eq("EUR"), any())).thenThrow(new ExternalServiceException("caido", null));
        LocalDate aug = LocalDate.of(2026, 8, 3);
        buy(eth, "1", "1000", "USD", aug);
        assertThat(rates.history("USD")).extracting(ExchangeRateResponse::date).doesNotContain(aug);
        assertThat(assets.holdings("EUR").getFirst().quantity()).isEqualByComparingTo("3");
    }
}
