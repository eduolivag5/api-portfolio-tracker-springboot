package com.eduoliva.portfolioapi.entity.enums;

/** Medio por el que se mueve el dinero. */
public enum PaymentMethod {
    CARD,
    CASH,
    /** Transferencia bancaria. */
    TRANSFER,
    BIZUM,
    /** Domiciliacion. */
    DIRECT_DEBIT,
    OTHER
}
