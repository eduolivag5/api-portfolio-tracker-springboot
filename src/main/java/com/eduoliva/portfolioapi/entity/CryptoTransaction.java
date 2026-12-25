package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Operacion sobre una criptomoneda (compra, venta, transferencia, staking...). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "crypto_transactions", indexes = @Index(name = "idx_crypto_tx_date", columnList = "transaction_date"))
public class CryptoTransaction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CryptoAsset asset;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CryptoTransactionType type;

    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal quantity;

    /** Precio por unidad en fiat en el momento de la operacion (obligatorio en BUY/SELL). */
    @Column(name = "price_per_unit", precision = 30, scale = 10)
    private BigDecimal pricePerUnit;

    @Column(name = "fiat_currency", nullable = false, length = 3)
    private String fiatCurrency = "EUR";

    @Column(precision = 38, scale = 18)
    private BigDecimal fee;

    /** Moneda de la comision: un fiat (EUR) o el propio simbolo de la cripto. */
    @Column(name = "fee_currency", length = 20)
    private String feeCurrency;

    @Column(name = "transaction_date", nullable = false)
    private LocalDateTime transactionDate;

    /** Exchange o wallet (ej. "Binance", "Ledger"). */
    @Column(length = 100)
    private String platform;

    @Column(name = "tx_hash", length = 150)
    private String txHash;

    @Column(length = 500)
    private String notes;
}
