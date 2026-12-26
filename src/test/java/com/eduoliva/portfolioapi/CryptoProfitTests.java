package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.CryptoAssetRequest;
import com.eduoliva.portfolioapi.dto.CryptoHoldingResponse;
import com.eduoliva.portfolioapi.dto.CryptoTransactionRequest;
import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.service.CryptoAssetService;
import com.eduoliva.portfolioapi.service.CryptoTransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Compras y ventas de cripto: coste medio, beneficio realizado y no realizado, y control de saldo. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CryptoProfitTests {

    @Autowired CryptoAssetService assets;
    @Autowired CryptoTransactionService trades;

    private static BigDecimal dec(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private Long trade(Long asset, CryptoTransactionType type, String quantity, String price, String fee, int day) {
        return trades.create(new CryptoTransactionRequest(asset, type, dec(quantity), dec(price), "USD", dec(fee),
                fee == null ? null : "USD", LocalDateTime.of(2026, 3, day, 12, 0), null, null, null)).id();
    }

    private CryptoHoldingResponse holding(Long asset) {
        return assets.holding(asset);
    }

    @Test
    void averageCostWithBuysSellsAndRewards() {
        Long btc = assets.create(new CryptoAssetRequest("BTC", "Bitcoin", null, dec("40000"), null, null)).id();
        trade(btc, CryptoTransactionType.BUY, "1", "10000", "10", 1);   // coste 10.010
        trade(btc, CryptoTransactionType.BUY, "1", "20000", null, 2);   // coste 30.010 por 2
        trade(btc, CryptoTransactionType.SELL, "0.5", "30000", "15", 3); // cobra 14.985, coste vendido 7.502,50
        trade(btc, CryptoTransactionType.STAKING_REWARD, "0.5", null, null, 4);

        CryptoHoldingResponse h = holding(btc);
        assertThat(h.currency()).isEqualTo("USD");
        assertThat(h.quantity()).isEqualByComparingTo("2");
        assertThat(h.totalInvested()).isEqualByComparingTo("30010");
        assertThat(h.totalSoldProceeds()).isEqualByComparingTo("14985");
        assertThat(h.realizedProfitLoss()).isEqualByComparingTo("7482.50");
        assertThat(h.costBasis()).isEqualByComparingTo("22507.50");
        assertThat(h.averageBuyPrice()).isEqualByComparingTo("11253.75");
        assertThat(h.currentValue()).isEqualByComparingTo("80000");
        assertThat(h.unrealizedProfitLoss()).isEqualByComparingTo("57492.50");
        assertThat(h.totalProfitLoss()).isEqualByComparingTo("64975");
    }

    @Test
    void transfersKeepTheAverageCostAndClosedPositionsKeepRealizedProfit() {
        Long eth = assets.create(new CryptoAssetRequest("ETH", "Ethereum", null, dec("3000"), null, null)).id();
        trade(eth, CryptoTransactionType.BUY, "2", "1000", null, 1);
        trade(eth, CryptoTransactionType.TRANSFER_OUT, "1", null, null, 2); // a otra wallet propia
        trade(eth, CryptoTransactionType.TRANSFER_IN, "1", null, null, 3);  // vuelve
        assertThat(holding(eth).averageBuyPrice()).isEqualByComparingTo("1000");
        assertThat(holding(eth).realizedProfitLoss()).isEqualByComparingTo("0");

        trade(eth, CryptoTransactionType.SELL, "2", "1500", null, 4);
        CryptoHoldingResponse closed = holding(eth);
        assertThat(closed.quantity()).isEqualByComparingTo("0");
        assertThat(closed.costBasis()).isEqualByComparingTo("0");
        assertThat(closed.averageBuyPrice()).isNull();
        assertThat(closed.realizedProfitLoss()).isEqualByComparingTo("1000");
        assertThat(closed.totalProfitLoss()).isEqualByComparingTo("1000");
    }

    @Test
    void rejectsSellingMoreThanOwned() {
        Long sol = assets.create(new CryptoAssetRequest("SOL", "Solana", null, dec("150"), null, null)).id();
        assertThatThrownBy(() -> trade(sol, CryptoTransactionType.SELL, "1", "100", null, 1)).isInstanceOf(BusinessException.class);

        trade(sol, CryptoTransactionType.BUY, "10", "100", null, 1);
        Long reward = trade(sol, CryptoTransactionType.STAKING_REWARD, "1", null, null, 2);
        trade(sol, CryptoTransactionType.SELL, "10.5", "120", null, 3);
        assertThatThrownBy(() -> trade(sol, CryptoTransactionType.TRANSFER_OUT, "1", null, null, 4)).isInstanceOf(BusinessException.class);
        // Sin la recompensa, la venta del dia 3 se quedaria sin saldo
        assertThatThrownBy(() -> trades.delete(reward)).isInstanceOf(BusinessException.class);
        assertThat(holding(sol).quantity()).isEqualByComparingTo("0.5");
    }
}
