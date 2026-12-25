package com.eduoliva.portfolioapi.entity.enums;

public enum InvestmentTransactionType {
    /** Compra (suma titulos y coste). */
    BUY,
    /** Venta (resta titulos). */
    SELL,
    /** Dividendo o cupon cobrado (no cambia los titulos). */
    DIVIDEND,
    /** Split o ampliacion liberada: titulos nuevos recibidos sin coste. */
    SPLIT
}
