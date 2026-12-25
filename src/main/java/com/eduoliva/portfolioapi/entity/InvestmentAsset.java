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
}
