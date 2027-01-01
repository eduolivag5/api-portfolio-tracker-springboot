package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.PlannedMovementRequest;
import com.eduoliva.portfolioapi.dto.PlannedMovementResponse;
import com.eduoliva.portfolioapi.entity.PlannedMovement;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.enums.PlanFrequency;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.PlannedMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class PlannedMovementService {

    private final PlannedMovementRepository repository;
    private final CategoryService categoryService;
    private final ExchangeRateService exchangeRateService;

    /** Todos los ingresos y gastos planificados, o solo los que caen (al menos un mes) en un año. */
    @Transactional(readOnly = true)
    public List<PlannedMovementResponse> findAll(Integer year) {
        return repository.findAllByOrderByStartMonthAscNameAsc().stream()
                .filter(p -> year == null || touchesYear(p, year))
                .map(PlannedMovementResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PlannedMovementResponse findById(Long id) {
        return PlannedMovementResponse.from(getEntity(id));
    }

    public PlannedMovementResponse create(PlannedMovementRequest request) {
        PlannedMovement p = new PlannedMovement();
        apply(p, request);
        return PlannedMovementResponse.from(repository.save(p));
    }

    public PlannedMovementResponse update(Long id, PlannedMovementRequest request) {
        PlannedMovement p = getEntity(id);
        apply(p, request);
        return PlannedMovementResponse.from(repository.save(p));
    }

    public void delete(Long id) {
        repository.delete(getEntity(id));
    }

    /**
     * Efecto acumulado de lo planificado, en moneda base, a fin de cada uno de los proximos meses (ingresos en positivo,
     * gastos en negativo): el elemento k-1 es lo que habra entrado menos lo que habra salido a fin del mes actual + k.
     * De lo compartido solo cuenta tu parte.
     * <ul>
     *     <li>Puntuales: cuentan si no estan hechos y su mes es el actual o posterior (los del mes actual, en el
     *     primer punto). Los de meses pasados no hechos se ignoran: ya no se sabe si se hicieron.</li>
     *     <li>Mensuales: cuentan desde el mes siguiente al actual (el del mes actual ya esta, o no, en el saldo de
     *     hoy) hasta su ultimo mes.</li>
     * </ul>
     */
    @Transactional(readOnly = true)
    public double[] cumulativeNet(YearMonth currentMonth, int months) {
        double[] perMonth = new double[months];
        if (months <= 0) {
            return perMonth;
        }
        CurrencyConverter converter = exchangeRateService.converter();
        LocalDate today = LocalDate.now();
        for (PlannedMovement p : repository.findAll()) {
            double amount = converter.toBase(p.ownedAmount(), p.getCurrency(), today).doubleValue()
                    * (p.getType() == TransactionType.INCOME ? 1 : -1);
            YearMonth start = YearMonth.from(p.getStartMonth());
            if (p.getFrequency() == PlanFrequency.ONCE) {
                if (p.isDone() || start.isBefore(currentMonth)) {
                    continue;
                }
                long k = Math.max(1, ChronoUnit.MONTHS.between(currentMonth, start));
                if (k <= months) {
                    perMonth[(int) k - 1] += amount;
                }
            } else {
                YearMonth end = p.getEndMonth() == null ? null : YearMonth.from(p.getEndMonth());
                for (int k = 1; k <= months; k++) {
                    YearMonth m = currentMonth.plusMonths(k);
                    if (!m.isBefore(start) && (end == null || !m.isAfter(end))) {
                        perMonth[k - 1] += amount;
                    }
                }
            }
        }
        for (int i = 1; i < months; i++) {
            perMonth[i] += perMonth[i - 1];
        }
        return perMonth;
    }

    private static boolean touchesYear(PlannedMovement p, int year) {
        YearMonth start = YearMonth.from(p.getStartMonth());
        if (p.getFrequency() == PlanFrequency.ONCE) {
            return start.getYear() == year;
        }
        return start.getYear() <= year && (p.getEndMonth() == null || p.getEndMonth().getYear() >= year);
    }

    private PlannedMovement getEntity(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Movimiento planificado", id));
    }

    private void apply(PlannedMovement p, PlannedMovementRequest r) {
        boolean monthly = r.frequency() == PlanFrequency.MONTHLY;
        if (monthly && r.endMonth() != null && r.endMonth().isBefore(r.startMonth())) {
            throw new BusinessException("El ultimo mes no puede ser anterior al primero");
        }
        TransactionType type = r.type() != null ? r.type() : TransactionType.EXPENSE;
        Category category = r.categoryId() != null ? categoryService.getEntity(r.categoryId()) : null;
        if (category != null && category.getType() != type) {
            throw new BusinessException(type == TransactionType.INCOME
                    ? "Un ingreso planificado solo puede ir en una categoria de ingresos"
                    : "Un gasto planificado solo puede ir en una categoria de gastos");
        }
        p.setType(type);
        p.setName(r.name().trim());
        p.setAmount(r.amount());
        // 100 % es lo mismo que no compartido: se guarda vacio
        p.setSharePercent(r.sharePercent() == null || r.sharePercent().compareTo(BigDecimal.valueOf(100)) == 0 ? null : r.sharePercent());
        p.setCurrency(r.currency() != null ? r.currency() : exchangeRateService.getBaseCurrency());
        p.setFrequency(r.frequency());
        p.setStartMonth(r.startMonth().atDay(1));
        p.setEndMonth(monthly && r.endMonth() != null ? r.endMonth().atDay(1) : null);
        p.setCategory(category);
        p.setDone(!monthly && Boolean.TRUE.equals(r.done()));
        p.setNotes(r.notes() == null || r.notes().isBlank() ? null : r.notes().trim());
    }
}
