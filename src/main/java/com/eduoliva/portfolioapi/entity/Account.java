package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.Frequency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Cuenta (bancaria, deposito, broker, efectivo, prestamo...). Solo guarda el saldo, no datos bancarios.
 * En las deudas (ver {@link AccountType#isLiability()}) el saldo es lo pendiente de pagar, en positivo.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "accounts")
public class Account extends BaseEntity {

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AccountType type;

    /** Nombre de la entidad (ej. "BBVA", "Revolut"). Opcional. */
    @Column(length = 100)
    private String institution;

    @Column(nullable = false, length = 3)
    private String currency = "EUR";

    @Column(name = "current_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal currentBalance = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean active = true;

    /** Interes nominal anual (TIN) en %: el que paga la cuenta o el que se paga por la deuda. */
    @Column(name = "annual_interest_rate", precision = 7, scale = 4)
    private BigDecimal annualInterestRate;

    /** Cada cuanto se abonan los intereses. Null = al vencimiento o desconocido. */
    @Enumerated(EnumType.STRING)
    @Column(name = "interest_frequency", length = 20)
    private Frequency interestFrequency;

    /** Capital depositado o prestado al inicio. */
    @Column(name = "initial_amount", precision = 19, scale = 2)
    private BigDecimal initialAmount;

    @Column(name = "opening_date")
    private LocalDate openingDate;

    /** Vencimiento del deposito o fecha de la ultima cuota del prestamo. */
    @Column(name = "maturity_date")
    private LocalDate maturityDate;

    /** Cuota mensual del prestamo. */
    @Column(name = "monthly_payment", precision = 19, scale = 2)
    private BigDecimal monthlyPayment;

    @Column(length = 500)
    private String notes;

    /** Saldo con signo: negativo si es una deuda. */
    public BigDecimal getSignedBalance() {
        return type.signed(currentBalance);
    }
}
