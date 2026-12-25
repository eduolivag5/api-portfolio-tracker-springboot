package com.eduoliva.portfolioapi.entity.enums;

public enum CryptoTransactionType {
    /** Compra con fiat (suma cantidad, cuenta como inversion). */
    BUY,
    /** Venta a fiat (resta cantidad). */
    SELL,
    /** Entrada desde fuera (suma cantidad). */
    TRANSFER_IN,
    /** Salida hacia fuera (resta cantidad). */
    TRANSFER_OUT,
    /** Recompensa de staking (suma cantidad, coste 0). */
    STAKING_REWARD,
    /** Airdrop (suma cantidad, coste 0). */
    AIRDROP;

    public boolean isInflow() {
        return this == BUY || this == TRANSFER_IN || this == STAKING_REWARD || this == AIRDROP;
    }
}
