package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** Accion, ETF, fondo o bono. Los titulos en cartera se calculan a partir de sus operaciones. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "investment_assets")
public class InvestmentAsset extends BaseEntity {

    /** Ticker o identificador corto (ej. "AAPL", "SAN.MC"). */
    @Column(nullable = false, unique = true, length = 20)
    private String symbol;

    @Column(length = 12)
    private String isin;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvestmentAssetType type;

    /** Moneda de cotizacion. Los importes de sus operaciones van en esta moneda. */
    @Column(nullable = false, length = 3)
    private String currency = "EUR";

    @Column(name = "current_price", precision = 19, scale = 6)
    private BigDecimal currentPrice;

    @Column(name = "price_updated_at")
    private Instant priceUpdatedAt;

    @Column(length = 500)
    private String notes;

    /** Simbolo en Yahoo Finance (ej. "AAPL", "0P00000RQC.F"): con el, el precio se actualiza solo. Null = precio a mano. */
    @Column(name = "price_symbol", length = 30)
    private String priceSymbol;

    /** Si Yahoo da su precio en centimos (Londres, en peniques): se divide entre 100. */
    @Column(name = "minor_units", nullable = false)
    private boolean minorUnits;

    /** Variacion del precio en la ultima sesion, en %. */
    @Column(name = "day_change_percent", precision = 19, scale = 6)
    private BigDecimal dayChangePercent;

    /** Precio por titulo al que se quiere vender (en {@link #targetPriceCurrency}); null sin objetivo. */
    @Column(name = "target_price", precision = 30, scale = 10)
    private BigDecimal targetPrice;

    @Column(name = "target_price_currency", length = 3)
    private String targetPriceCurrency;
}
