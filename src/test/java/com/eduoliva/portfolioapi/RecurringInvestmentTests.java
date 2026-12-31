package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.RecurringInvestmentRequest;
import com.eduoliva.portfolioapi.dto.RecurringInvestmentResponse;
import com.eduoliva.portfolioapi.entity.InvestmentTransaction;
import com.eduoliva.portfolioapi.entity.enums.Frequency;
import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import com.eduoliva.portfolioapi.entity.enums.TradeSide;
import com.eduoliva.portfolioapi.repository.InvestmentAssetRepository;
import com.eduoliva.portfolioapi.repository.InvestmentTransactionRepository;
import com.eduoliva.portfolioapi.repository.RecurringInvestmentRepository;
import com.eduoliva.portfolioapi.service.InvestmentAssetService;
import com.eduoliva.portfolioapi.service.MarketPriceClient;
import com.eduoliva.portfolioapi.service.RecurringInvestmentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Compras y ventas recurrentes. Sin @Transactional: cada operacion se apunta en su propia transaccion, asi que los
 * datos se borran al acabar cada test.
 */
@SpringBootTest
@ActiveProfiles("test")
class RecurringInvestmentTests {

    private static final LocalDate TODAY = LocalDate.now();

    @MockitoBean MarketPriceClient market;
    @Autowired InvestmentAssetService assets;
    @Autowired RecurringInvestmentService recurring;
    @Autowired RecurringInvestmentRepository recurringRepository;
    @Autowired InvestmentTransactionRepository transactionRepository;
    @Autowired InvestmentAssetRepository assetRepository;

    @AfterEach
    void cleanUp() {
        recurringRepository.deleteAll();
        transactionRepository.deleteAll();
        assetRepository.deleteAll();
    }

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }

    private Long fund(String symbol, String price) {
        when(market.quote(symbol)).thenReturn(Optional.of(new MarketPriceClient.Quote(symbol, "Fondo indexado",
                InvestmentAssetType.MUTUAL_FUND, "EUR", false, dec(price), null)));
        return assets.createFromMarket(symbol).id();
    }

    @Test
    void monthlyBuyCatchesUpAtEachDaysClose() {
        Long fund = fund("0P0000TEST1.F", "200");
        TreeMap<LocalDate, BigDecimal> closes = new TreeMap<>();
        for (int i = 1; i <= 100; i++) {
            closes.put(TODAY.minusDays(i), dec("100"));
        }
        when(market.dailyCloses(eq("0P0000TEST1.F"), any(), anyBoolean())).thenReturn(closes);

        RecurringInvestmentResponse r = recurring.create(new RecurringInvestmentRequest(null, fund, TradeSide.BUY,
                dec("100"), null, null, null, null, Frequency.MONTHLY, TODAY.minusMonths(2), null, true, null));

        // Hace dos meses y hace uno, al cierre de aquel dia (100); hoy, al precio actual (200)
        List<InvestmentTransaction> txs = transactionRepository.findAll().stream()
                .sorted(Comparator.comparing(InvestmentTransaction::getTransactionDate)).toList();
        assertThat(txs).hasSize(3);
        assertThat(txs.get(0).getTransactionDate()).isEqualTo(TODAY.minusMonths(2));
        assertThat(txs.get(0).getQuantity()).isEqualByComparingTo("1");
        assertThat(txs.get(2).getTransactionDate()).isEqualTo(TODAY);
        assertThat(txs.get(2).getQuantity()).isEqualByComparingTo("0.5");
        assertThat(r.nextDate()).isEqualTo(TODAY.minusMonths(2).plusMonths(3));
        assertThat(r.lastGeneratedDate()).isEqualTo(TODAY);
        assertThat(r.currency()).isEqualTo("EUR");
    }

    @Test
    void sellingMoreThanOwnedPausesWithTheReason() {
        Long fund = fund("0P0000TEST2.F", "50");

        RecurringInvestmentResponse r = recurring.create(new RecurringInvestmentRequest(null, fund, TradeSide.SELL,
                null, dec("5"), null, null, null, Frequency.WEEKLY, TODAY, null, true, null));

        assertThat(r.active()).isFalse();
        assertThat(r.lastError()).isNotBlank();
        assertThat(transactionRepository.findAll()).isEmpty();
    }

    @Test
    void futureStartDoesNotGenerateYet() {
        Long fund = fund("0P0000TEST3.F", "10");

        RecurringInvestmentResponse r = recurring.create(new RecurringInvestmentRequest(null, fund, TradeSide.BUY,
                dec("50"), null, null, null, null, Frequency.MONTHLY, TODAY.plusDays(3), null, true, null));

        assertThat(r.nextDate()).isEqualTo(TODAY.plusDays(3));
        assertThat(transactionRepository.findAll()).isEmpty();
    }
}
