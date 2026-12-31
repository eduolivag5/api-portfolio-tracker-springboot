package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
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

/** Movimiento de ingreso o gasto. El importe siempre es positivo; el signo lo da el tipo. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "transactions", indexes = @Index(name = "idx_transactions_date", columnList = "transaction_date"))
public class Transaction extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency = "EUR";

    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;

    @Column(nullable = false, length = 255)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Category category;

    /** Cuenta asociada (opcional). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20)
    private PaymentMethod paymentMethod;

    /** Persona o comercio con quien se hace (opcional). */
    @Column(length = 100)
    private String counterparty;

    /**
     * Gasto que devuelve este ingreso (ej. el bizum de un amigo por su parte de una cena). Un ingreso vinculado
     * no cuenta como ingreso: reduce ese gasto, en su fecha y su categoria.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reimbursed_transaction_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Transaction reimbursedTransaction;

    /** Recurrente que lo genero (null si se creo a mano). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recurring_transaction_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private RecurringTransaction recurringTransaction;

    @Column(length = 500)
    private String notes;

    /** Grupo en el que se ha metido a mano (ej. "Viaje Alemania"); null si no esta en ninguno. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private TransactionGroup transactionGroup;
}
