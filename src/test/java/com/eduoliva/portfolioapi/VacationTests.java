package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.VacationPlanRequest;
import com.eduoliva.portfolioapi.dto.VacationPlanResponse;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.service.VacationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Vacaciones elegidas en el calendario de Planificacion. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class VacationTests {

    @Autowired VacationService vacations;

    @Test
    void aYearWithoutPlanHas24DaysAndNoneChosen() {
        VacationPlanResponse plan = vacations.find(2027);

        assertThat(plan.allowance()).isEqualTo(24);
        assertThat(plan.days()).isEmpty();
    }

    @Test
    void chosenDaysAreSavedSortedAndReplacedOnTheNextSave() {
        vacations.save(2027, new VacationPlanRequest(24, List.of(LocalDate.of(2027, 8, 3), LocalDate.of(2027, 8, 2), LocalDate.of(2027, 8, 2))));
        assertThat(vacations.find(2027).days()).containsExactly(LocalDate.of(2027, 8, 2), LocalDate.of(2027, 8, 3));

        vacations.save(2027, new VacationPlanRequest(24, List.of(LocalDate.of(2027, 12, 7))));
        assertThat(vacations.find(2027).days()).containsExactly(LocalDate.of(2027, 12, 7));
    }

    @Test
    void weekendsOtherYearsAndMoreDaysThanAllowedAreRejected() {
        assertThatThrownBy(() -> vacations.save(2027, new VacationPlanRequest(24, List.of(LocalDate.of(2027, 8, 7)))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("fin de semana");
        assertThatThrownBy(() -> vacations.save(2027, new VacationPlanRequest(24, List.of(LocalDate.of(2028, 8, 2)))))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> vacations.save(2027, new VacationPlanRequest(1, List.of(LocalDate.of(2027, 8, 2), LocalDate.of(2027, 8, 3)))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("solo tienes 1");
    }
}
