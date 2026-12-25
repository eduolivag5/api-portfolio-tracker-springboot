package com.eduoliva.portfolioapi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Valor de una unidad de una divisa en la moneda base, desde una fecha (un registro por divisa y dia). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "exchange_rates", uniqueConstraints = @UniqueConstraint(columnNames = {"currency", "rate_date"}))
public class ExchangeRate extends BaseEntity {

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "rate_date", nullable = false)
    private LocalDate rateDate;

    @Column(nullable = false, precision = 24, scale = 12)
    private BigDecimal rate;
}
