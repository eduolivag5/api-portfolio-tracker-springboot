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
import java.math.RoundingMode;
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

    /** Ultimo mes (dia 1) cuyos intereses ya se apuntaron solos, o se vio que estaban apuntados a mano. */
    @Column(name = "last_interest_month")
    private LocalDate lastInterestMonth;

    /**
     * Parte de la cuenta que es tuya, en % (ej. 50 en una cuenta compartida a medias). Solo esa parte cuenta en el
     * patrimonio y en los totales. Null = 100%. 0 = cuenta de otra persona (solo para registrar sus traspasos).
     */
    @Column(name = "ownership_percent", precision = 5, scale = 2)
    private BigDecimal ownershipPercent;

    /** Nombre de su tarjeta en Cartera (Apple Pay): los pagos con ella que llegan desde Atajos se apuntan en esta cuenta. */
    @Column(name = "wallet_card_name", length = 100)
    private String walletCardName;

    /** Porcentaje de propiedad efectivo: el indicado o 100 si no se ha indicado. */
    public BigDecimal getEffectiveOwnershipPercent() {
        return ownershipPercent != null ? ownershipPercent : BigDecimal.valueOf(100);
    }

    /** La parte de un importe de esta cuenta que corresponde segun el porcentaje de propiedad. */
    public BigDecimal ownedShare(BigDecimal amount) {
        if (ownershipPercent == null || ownershipPercent.compareTo(BigDecimal.valueOf(100)) == 0) {
            return amount;
        }
        return amount.multiply(ownershipPercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /** Saldo con signo: negativo si es una deuda. */
    public BigDecimal getSignedBalance() {
        return type.signed(currentBalance);
    }
}
