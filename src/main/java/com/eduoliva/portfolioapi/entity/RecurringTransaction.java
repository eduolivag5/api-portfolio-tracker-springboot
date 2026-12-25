package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.Frequency;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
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

/** Ingreso o gasto que se repite (nomina, alquiler, suscripciones...). Genera un movimiento en cada fecha. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "recurring_transactions")
public class RecurringTransaction extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency = "EUR";

    @Column(nullable = false, length = 255)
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

    /** Fecha del proximo movimiento por generar. Null si ya ha terminado. */
    @Column(name = "next_date")
    private LocalDate nextDate;

    @Column(name = "last_generated_date")
    private LocalDate lastGeneratedDate;

    /** Si es una suscripcion a un servicio (Netflix, gimnasio...). */
    @Column(nullable = false)
    private boolean subscription;

    /** False = en pausa: no genera movimientos. */
    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Account account;

    @Column(length = 500)
    private String notes;

    /** Primera repeticion en o despues de una fecha, o null si ya habria terminado. */
    public LocalDate occurrenceOnOrAfter(LocalDate date) {
        LocalDate occurrence = frequency.firstOnOrAfter(startDate, date);
        return endDate != null && occurrence.isAfter(endDate) ? null : occurrence;
    }
}
