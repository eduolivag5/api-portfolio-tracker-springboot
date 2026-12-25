package com.eduoliva.portfolioapi.entity.enums;

import java.math.BigDecimal;

public enum AccountType {
    /** Cuenta corriente. */
    CHECKING,
    /** Cuenta de ahorro sin remunerar. */
    SAVINGS,
    /** Cuenta remunerada: paga intereses por el saldo, sin plazo. */
    REMUNERATED,
    /** Deposito a plazo fijo. */
    DEPOSIT,
    INVESTMENT,
    BROKER,
    PENSION,
    CASH,
    /** Prestamo personal, de coche, de estudios... (deuda). */
    LOAN,
    /** Hipoteca (deuda). */
    MORTGAGE,
    /** Tarjeta de credito (deuda). */
    CREDIT_CARD,
    OTHER;

    /** Deudas: su saldo es lo que queda por pagar, en positivo, y resta en los totales. */
    public boolean isLiability() {
        return this == LOAN || this == MORTGAGE || this == CREDIT_CARD;
    }

    /** Deudas que se devuelven en cuotas mensuales. */
    public boolean isAmortizable() {
        return this == LOAN || this == MORTGAGE;
    }

    /** Aportacion de un saldo al patrimonio: negativa si es una deuda. */
    public BigDecimal signed(BigDecimal balance) {
        return isLiability() ? balance.negate() : balance;
    }
}
