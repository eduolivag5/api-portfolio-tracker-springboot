package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.BudgetRuleKind;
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
import java.time.YearMonth;

/**
 * Objetivo que se repite todos los meses: ahorrar al menos X, o no gastar mas de X en una categoria. Vale desde
 * startMonth hasta endMonth (incluido; null = sin fin). Al cambiar la cantidad, la regla vieja se cierra en el mes
 * anterior y empieza otra: asi los meses pasados se siguen juzgando con el objetivo que tenian.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "budget_rules")
public class BudgetRule extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BudgetRuleKind kind;

    /** Solo en los de categoria. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Category category;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    /** Primer dia del primer mes en que vale. */
    @Column(name = "start_month", nullable = false)
    private LocalDate startMonth;

    /** Primer dia del ultimo mes en que vale; null si sigue vigente. */
    @Column(name = "end_month")
    private LocalDate endMonth;

    public boolean appliesTo(YearMonth month) {
        LocalDate day = month.atDay(1);
        return !startMonth.isAfter(day) && (endMonth == null || !endMonth.isBefore(day));
    }

    public boolean isActive() {
        return endMonth == null;
    }
}
