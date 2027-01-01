package com.eduoliva.portfolioapi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Dias de vacaciones elegidos en un año y cuantos se tienen. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vacation_plans")
public class VacationPlan extends BaseEntity {

    @Column(name = "plan_year", nullable = false, unique = true)
    private int year;

    /** Dias de vacaciones que se tienen ese año. */
    @Column(nullable = false)
    private int allowance;

    /** Dias elegidos, ordenados, como fechas ISO separadas por comas (cambiar los dias actualiza la fila). */
    @Column(length = 4000, nullable = false)
    private String days = "";

    public List<LocalDate> getDayList() {
        return days.isBlank() ? List.of() : Arrays.stream(days.split(",")).map(LocalDate::parse).toList();
    }

    public void setDayList(List<LocalDate> list) {
        days = list.stream().distinct().sorted().map(LocalDate::toString).collect(Collectors.joining(","));
    }
}
