package com.eduoliva.portfolioapi.entity;

import com.eduoliva.portfolioapi.entity.enums.Frequency;
import com.eduoliva.portfolioapi.entity.enums.TradeSide;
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

/**
 * Compra o venta que se repite (aportacion mensual a un fondo, compra semanal de bitcoin...) de una cripto o de una
 * accion, ETF o fondo. En cada fecha se apunta la operacion al precio de ese dia: por un importe fijo o por una
 * cantidad fija.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "recurring_investments")
public class RecurringInvestment extends BaseEntity {

    /** La cripto (o null si es una accion, ETF o fondo). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crypto_asset_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CryptoAsset cryptoAsset;

    /** La accion, ETF o fondo (o null si es una cripto). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "investment_asset_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private InvestmentAsset investmentAsset;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TradeSide side;

    /** Importe de cada operacion (sin comisiones), en {@link #currency}. Null si va por cantidad. */
    @Column(precision = 19, scale = 2)
    private BigDecimal amount;

    /** Cantidad de cada operacion. Null si va por importe. */
    @Column(precision = 38, scale = 18)
    private BigDecimal quantity;

    /** Moneda del importe, del precio y de la comision (en acciones y fondos, la de cotizacion). */
    @Column(nullable = false, length = 3)
    private String currency = "EUR";

    @Column(precision = 19, scale = 2)
    private BigDecimal fee;

    /** Exchange o broker (solo informativo). */
    @Column(length = 100)
    private String platform;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Frequency frequency;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Ultimo dia en que puede repetirse. Null = indefinido. */
    @Column(name = "end_date")
    private LocalDate endDate;

    /** Proxima operacion por apuntar. Null si ya ha terminado. */
    @Column(name = "next_date")
    private LocalDate nextDate;

    @Column(name = "last_generated_date")
    private LocalDate lastGeneratedDate;

    /** False = en pausa: no apunta operaciones. */
    @Column(nullable = false)
    private boolean active = true;

    /** Por que se paro sola (p. ej. no habia suficiente para vender). */
    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(length = 500)
    private String notes;

    /** Primera repeticion en o despues de una fecha, o null si ya habria terminado. */
    public LocalDate occurrenceOnOrAfter(LocalDate date) {
        LocalDate occurrence = frequency.firstOnOrAfter(startDate, date);
        return endDate != null && occurrence.isAfter(endDate) ? null : occurrence;
    }
}
