package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.PlanFrequency;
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
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Ingreso o gasto que se prevé (comprar un ordenador en marzo, un viaje en julio, 200 € al mes de suministros, una paga
 * extra en junio): no es un movimiento, sino un plan que suma (ingreso) o resta (gasto) en la prevision del patrimonio.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "planned_movements")
public class PlannedMovement extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransactionType type = TransactionType.EXPENSE;

    @Column(nullable = false, length = 150)
    private String name;

    /** Importe aproximado total (en los mensuales, el de cada mes), aunque sea compartido. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    /** Tu parte, en porcentaje, si es compartido (con tu pareja, 50). Null = todo tuyo. */
    @Column(name = "share_percent", precision = 5, scale = 2)
    private BigDecimal sharePercent;

    @Column(nullable = false, length = 3)
    private String currency = "EUR";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PlanFrequency frequency;

    /** Primer dia del mes del movimiento (en los mensuales, del primer mes). */
    @Column(name = "start_month", nullable = false)
    private LocalDate startMonth;

    /** Primer dia del ultimo mes (solo mensuales). Null = sin fin. */
    @Column(name = "end_month")
    private LocalDate endMonth;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Category category;

    /** Ya hecho o cobrado (solo puntuales): deja de contar en la prevision porque ya esta en los movimientos. */
    @Column(nullable = false)
    private boolean done;

    @Column(length = 500)
    private String notes;

    /** Lo que te toca a ti del importe: todo, o tu parte si es compartido. */
    public BigDecimal ownedAmount() {
        if (sharePercent == null || sharePercent.compareTo(BigDecimal.valueOf(100)) == 0) {
            return amount;
        }
        return amount.multiply(sharePercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }
}
