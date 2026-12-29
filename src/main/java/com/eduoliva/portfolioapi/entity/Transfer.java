package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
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

/** Traspaso entre dos cuentas propias. No es ingreso ni gasto: no cuenta en resumenes ni presupuestos. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "transfers", indexes = @Index(name = "idx_transfers_date", columnList = "transfer_date"))
public class Transfer extends BaseEntity {

    /** Null solo si la cuenta se ha borrado. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_account_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Account fromAccount;

    /** Null solo si la cuenta se ha borrado. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_account_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Account toAccount;

    /** Importe que sale, en la moneda de la cuenta de origen. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    /** Importe que llega, en la moneda de la cuenta de destino. */
    @Column(name = "received_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal receivedAmount;

    @Column(name = "received_currency", nullable = false, length = 3)
    private String receivedCurrency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method = PaymentMethod.TRANSFER;

    @Column(name = "transfer_date", nullable = false)
    private LocalDate transferDate;

    @Column(length = 255)
    private String description;

    @Column(length = 500)
    private String notes;

    /** Traspaso fijo que lo genero, si lo hay. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recurring_transfer_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private RecurringTransfer recurringTransfer;
}
