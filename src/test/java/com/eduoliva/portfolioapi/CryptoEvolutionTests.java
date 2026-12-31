package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.CryptoAssetRequest;
import com.eduoliva.portfolioapi.dto.CryptoEvolutionResponse;
import com.eduoliva.portfolioapi.dto.CryptoTransactionRequest;
import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;
import com.eduoliva.portfolioapi.service.CryptoAssetService;
import com.eduoliva.portfolioapi.service.CryptoEvolutionService;
import com.eduoliva.portfolioapi.service.CryptoPriceClient;
import com.eduoliva.portfolioapi.service.CryptoTransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** Evolucion de la cartera de cripto: valor de cada dia con el cierre historico y lo aportado neto. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CryptoEvolutionTests {

    @Autowired CryptoAssetService assets;
    @Autowired CryptoTransactionService trades;
    @Autowired CryptoEvolutionService evolution;
    @MockitoBean CryptoPriceClient prices;

    private static final LocalDate TODAY = LocalDate.now();

    private void trade(Long asset, CryptoTransactionType type, String quantity, String price, int daysAgo) {
        trades.create(new CryptoTransactionRequest(asset, type, new BigDecimal(quantity), new BigDecimal(price), "USD", null, null,
                LocalDateTime.of(TODAY.minusDays(daysAgo), java.time.LocalTime.NOON), null, null, null));
    }

    @Test
    void eachDayIsValuedAtItsCloseAndCountsWhatWasPutIn() {
        Long btc = assets.create(new CryptoAssetRequest("BTC", "Bitcoin", "1", new BigDecimal("40000"), null, null)).id();
        trade(btc, CryptoTransactionType.BUY, "1", "10000", 10);
        trade(btc, CryptoTransactionType.SELL, "0.5", "20000", 5);
        Map<LocalDate, BigDecimal> closes = new TreeMap<>();
        for (int i = 1; i <= 40; i++) {
            closes.put(TODAY.minusDays(i), new BigDecimal("20000"));
        }
        when(prices.dailyCloses(any(), any(), any(), eq("USD"))).thenReturn(Map.of("1", closes));

        CryptoEvolutionResponse r = evolution.evolution(30, "USD");

        assertThat(r.points()).hasSize(30);
        assertThat(r.withoutHistory()).isEmpty();
        // Antes de la compra no habia nada
        assertThat(r.points().getFirst().value()).isEqualByComparingTo("0");
        assertThat(r.points().getFirst().contributed()).isEqualByComparingTo("0");
        // El dia de la compra: 1 BTC al cierre de ese dia, y 10.000 aportados
        CryptoEvolutionResponse.Point bought = r.points().get(30 - 1 - 10);
        assertThat(bought.date()).isEqualTo(TODAY.minusDays(10));
        assertThat(bought.value()).isEqualByComparingTo("20000");
        assertThat(bought.contributed()).isEqualByComparingTo("10000");
        assertThat(bought.withdrawn()).isEqualByComparingTo("0");
        // Tras vender medio: queda 0,5; lo aportado sigue siendo todo lo comprado y lo cobrado va aparte
        CryptoEvolutionResponse.Point sold = r.points().get(30 - 1 - 5);
        assertThat(sold.value()).isEqualByComparingTo("10000");
        assertThat(sold.contributed()).isEqualByComparingTo("10000");
        assertThat(sold.withdrawn()).isEqualByComparingTo("10000");
        // Hoy, al precio actual
        assertThat(r.points().getLast().date()).isEqualTo(TODAY);
        assertThat(r.points().getLast().value()).isEqualByComparingTo("20000");
    }

    @Test
    void coinsWithoutHistoryUseTheCurrentPrice() {
        Long xyz = assets.create(new CryptoAssetRequest("XYZ", "Rara", null, new BigDecimal("2"), null, null)).id();
        trade(xyz, CryptoTransactionType.BUY, "100", "1", 3);
        // Sin id de CoinMarketCap no hay historico

        CryptoEvolutionResponse r = evolution.evolution(7, "USD");

        assertThat(r.withoutHistory()).containsExactly("XYZ");
        assertThat(r.points().get(7 - 1 - 3).value()).isEqualByComparingTo("200");
    }
}
