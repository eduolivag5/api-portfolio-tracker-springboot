package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.VacationPlanRequest;
import com.eduoliva.portfolioapi.dto.VacationPlanResponse;
import com.eduoliva.portfolioapi.entity.VacationPlan;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.repository.VacationPlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

/** Vacaciones de cada año. Los festivos los conoce la web (calendario laboral); aqui solo se descartan los fines de semana. */
@Service
@RequiredArgsConstructor
@Transactional
public class VacationService {

    /** Dias que se tienen si aun no se ha indicado otra cosa. */
    public static final int DEFAULT_ALLOWANCE = 24;

    private final VacationPlanRepository repository;

    @Transactional(readOnly = true)
    public VacationPlanResponse find(int year) {
        return repository.findByYear(year).map(VacationPlanResponse::from)
                .orElse(new VacationPlanResponse(year, DEFAULT_ALLOWANCE, List.of()));
    }

    public VacationPlanResponse save(int year, VacationPlanRequest request) {
        List<LocalDate> days = request.days().stream().distinct().sorted().toList();
        for (LocalDate day : days) {
            if (day.getYear() != year) {
                throw new BusinessException("El día " + day + " no es de " + year);
            }
            if (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
                throw new BusinessException("El día " + day + " es fin de semana: no gasta vacaciones");
            }
        }
        if (days.size() > request.allowance()) {
            throw new BusinessException("Has elegido " + days.size() + " días y solo tienes " + request.allowance());
        }
        VacationPlan plan = repository.findByYear(year).orElseGet(() -> {
            VacationPlan created = new VacationPlan();
            created.setYear(year);
            return created;
        });
        plan.setAllowance(request.allowance());
        plan.setDayList(days);
        return VacationPlanResponse.from(repository.save(plan));
    }
}
