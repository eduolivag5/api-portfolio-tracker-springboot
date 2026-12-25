package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.InvestmentTransactionType;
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
import java.time.LocalDate;

/** Compra, venta, dividendo o split de un activo. Los importes van en la moneda del activo. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "investment_transactions",
        indexes = @Index(name = "idx_investment_tx_date", columnList = "transaction_date"))
public class InvestmentTransaction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private InvestmentAsset asset;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvestmentTransactionType type;

    /** Titulos (admite fracciones). Null en dividendos. */
    @Column(precision = 19, scale = 8)
    private BigDecimal quantity;

    /** Precio por titulo (solo en BUY/SELL). */
    @Column(name = "price_per_unit", precision = 19, scale = 6)
    private BigDecimal pricePerUnit;

    /** Importe bruto cobrado (solo en DIVIDEND). */
    @Column(name = "gross_amount", precision = 19, scale = 2)
    private BigDecimal grossAmount;

    @Column(precision = 19, scale = 2)
    private BigDecimal fee;

    /** Impuestos o retenciones de la operacion. */
    @Column(precision = 19, scale = 2)
    private BigDecimal tax;

    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;

    /** Cuenta de valores donde se hizo (opcional). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Account account;

    @Column(length = 500)
    private String notes;
}
