package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.Frequency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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

/**
 * Traspaso que se repite entre dos cuentas propias (ej. 300 € al mes a la cuenta de ahorro). Genera un traspaso en
 * cada fecha. Como los traspasos, no es ingreso ni gasto.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "recurring_transfers")
public class RecurringTransfer extends BaseEntity {

    /** Null solo si la cuenta se ha borrado (y entonces deja de generar traspasos). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_account_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Account fromAccount;

    /** Null solo si la cuenta se ha borrado (y entonces deja de generar traspasos). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_account_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Account toAccount;

    /** Importe que sale en cada repeticion, en la moneda de la cuenta de origen. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 255)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Frequency frequency;

    /** Fecha de la primera repeticion; fija el dia de las siguientes. */
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Ultimo dia en que puede repetirse. Null = indefinido. */
    @Column(name = "end_date")
    private LocalDate endDate;

    /** Fecha del proximo traspaso por generar. Null si ya ha terminado. */
    @Column(name = "next_date")
    private LocalDate nextDate;

    @Column(name = "last_generated_date")
    private LocalDate lastGeneratedDate;

    /** False = en pausa: no genera traspasos. */
    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 500)
    private String notes;

    /** Primera repeticion en o despues de una fecha, o null si ya habria terminado. */
    public LocalDate occurrenceOnOrAfter(LocalDate date) {
        LocalDate occurrence = frequency.firstOnOrAfter(startDate, date);
        return endDate != null && occurrence.isAfter(endDate) ? null : occurrence;
    }
}
