package com.eduoliva.portfolioapi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;
import java.time.Instant;

/** Criptomoneda que se posee o se ha poseido (BTC, ETH...). La cantidad se calcula a partir de sus transacciones. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "crypto_assets")
public class CryptoAsset extends BaseEntity {

    @Column(nullable = false, unique = true, length = 20)
    private String symbol;

    @Column(nullable = false, length = 100)
    private String name;

    /** Id en CoinGecko u otra API de precios, para automatizar precios en el futuro. */
    @Column(name = "external_id", length = 100)
    private String externalId;

    @Column(name = "current_price", precision = 30, scale = 10)
    private BigDecimal currentPrice;

    @Column(name = "price_currency", nullable = false, length = 3)
    private String priceCurrency = "USD";

    @Column(name = "price_updated_at")
    private Instant priceUpdatedAt;

    @Column(length = 500)
    private String notes;

    /** Precio por unidad al que se quiere vender (en {@link #targetPriceCurrency}); null sin objetivo. */
    @Column(name = "target_price", precision = 30, scale = 10)
    private BigDecimal targetPrice;

    @Column(name = "target_price_currency", length = 3)
    private String targetPriceCurrency;

    /** En favoritos: solo de estas salen en el inicio los avisos de caidas lejos del precio objetivo. */
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean favorite;
}
