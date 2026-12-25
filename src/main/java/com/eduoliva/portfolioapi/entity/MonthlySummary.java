package com.eduoliva.portfolioapi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Resumen mensual (evolucion de ingresos, gastos y saldo total). Se recalcula a partir de los movimientos. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "monthly_summaries", uniqueConstraints = @UniqueConstraint(columnNames = {"period_year", "period_month"}))
public class MonthlySummary extends BaseEntity {

    @Column(name = "period_year", nullable = false)
    private int year;

    @Column(name = "period_month", nullable = false)
    private int month;

    @Column(name = "total_income", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalIncome = BigDecimal.ZERO;

    @Column(name = "total_expenses", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalExpenses = BigDecimal.ZERO;

    /** Ingresos - gastos. */
    @Column(name = "net_savings", nullable = false, precision = 19, scale = 2)
    private BigDecimal netSavings = BigDecimal.ZERO;

    /** Porcentaje de ahorro sobre ingresos (null si no hubo ingresos). */
    @Column(name = "savings_rate", precision = 7, scale = 2)
    private BigDecimal savingsRate;

    /** Suma de saldos de todas las cuentas a final de mes, restando las deudas (segun el historico de saldos). */
    @Column(name = "accounts_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal accountsBalance = BigDecimal.ZERO;

    @Column(length = 500)
    private String notes;
}
