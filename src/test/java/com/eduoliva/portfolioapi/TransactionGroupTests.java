package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.TransactionGroupRequest;
import com.eduoliva.portfolioapi.dto.TransactionGroupResponse;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.dto.TransactionResponse;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.service.TransactionGroupService;
import com.eduoliva.portfolioapi.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Movimientos agrupados a mano ("Viaje Alemania") y lo que suman. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TransactionGroupTests {

    private static final LocalDate DAY = LocalDate.of(2026, 5, 10);

    @Autowired TransactionGroupService groups;
    @Autowired TransactionService transactions;

    @Test
    void sumsWhatTheGroupedTransactionsCostAfterRefunds() {
        Long flight = expense("Vuelos Berlín", "180.00", DAY);
        Long hotel = expense("Hotel", "300.00", DAY.plusDays(2));
        Long dinner = expense("Cena", "90.00", DAY.plusDays(3));
        expense("Mercadona", "40.00", DAY); // no entra en el grupo
        // Un amigo devuelve 30 de la cena: el gasto cuenta 60 y la devolucion no es un ingreso
        Long refund = transactions.create(new TransactionRequest(TransactionType.INCOME, new BigDecimal("30.00"), null,
                DAY.plusDays(4), "Bizum Ana", null, null, null, null, dinner, null)).id();

        Long trip = groups.create(new TransactionGroupRequest("  Viaje Alemania ")).id();
        TransactionGroupResponse summary = groups.addTransactions(trip, List.of(flight, hotel, dinner, refund));

        assertThat(summary.name()).isEqualTo("Viaje Alemania");
        assertThat(summary.transactionCount()).isEqualTo(3);
        assertThat(summary.expenseTotal()).isEqualByComparingTo("540.00");
        assertThat(summary.incomeTotal()).isEqualByComparingTo("0");
        assertThat(summary.netTotal()).isEqualByComparingTo("-540.00");
        assertThat(summary.firstDate()).isEqualTo(DAY);
        assertThat(summary.lastDate()).isEqualTo(DAY.plusDays(3));

        // Cada movimiento dice en que grupo esta, y se pueden pedir los del grupo
        List<TransactionResponse> inGroup = transactions.search(null, null, null, null, null, null, trip);
        assertThat(inGroup).extracting(TransactionResponse::description)
                .containsExactlyInAnyOrder("Vuelos Berlín", "Hotel", "Cena", "Bizum Ana");
        assertThat(inGroup).allSatisfy(t -> assertThat(t.groupName()).isEqualTo("Viaje Alemania"));
    }

    @Test
    void movingAndUngroupingTransactions() {
        Long a = expense("Entradas concierto", "60.00", DAY);
        Long b = expense("Camiseta", "25.00", DAY);
        Long concert = groups.create(new TransactionGroupRequest("Concierto")).id();
        Long other = groups.create(new TransactionGroupRequest("Otro")).id();

        groups.addTransactions(concert, List.of(a, b));
        // Un movimiento esta en un grupo como mucho: meterlo en otro lo cambia
        groups.addTransactions(other, List.of(b));
        assertThat(groups.findById(concert).expenseTotal()).isEqualByComparingTo("60.00");
        assertThat(groups.findById(other).expenseTotal()).isEqualByComparingTo("25.00");

        groups.removeTransactions(List.of(a));
        assertThat(groups.findById(concert).transactionCount()).isZero();
        assertThat(transactions.findById(a).groupId()).isNull();

        // Editar un movimiento no lo saca de su grupo
        transactions.update(b, new TransactionRequest(TransactionType.EXPENSE, new BigDecimal("30.00"), null, DAY,
                "Camiseta", null, null, null, null, null, null));
        assertThat(transactions.findById(b).groupId()).isEqualTo(other);
    }

    @Test
    void deletingAGroupKeepsItsTransactions() {
        Long a = expense("Taxi", "20.00", DAY);
        Long group = groups.create(new TransactionGroupRequest("Boda")).id();
        groups.addTransactions(group, List.of(a));

        groups.delete(group);

        assertThat(transactions.findById(a).groupId()).isNull();
        assertThat(groups.findAll()).isEmpty();
    }

    @Test
    void namesAreUniqueAndUnknownIdsAreRejected() {
        Long trip = groups.create(new TransactionGroupRequest("Viaje")).id();
        assertThatThrownBy(() -> groups.create(new TransactionGroupRequest("viaje"))).isInstanceOf(BusinessException.class);
        Long other = groups.create(new TransactionGroupRequest("Otro")).id();
        assertThatThrownBy(() -> groups.rename(other, new TransactionGroupRequest("VIAJE"))).isInstanceOf(BusinessException.class);
        assertThat(groups.rename(trip, new TransactionGroupRequest("Viaje Roma")).name()).isEqualTo("Viaje Roma");

        assertThatThrownBy(() -> groups.addTransactions(trip, List.of(999_999L))).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> groups.findById(999_999L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listsGroupsWithTheMostRecentActivityFirst() {
        Long old = groups.create(new TransactionGroupRequest("A antiguo")).id();
        Long recent = groups.create(new TransactionGroupRequest("B reciente")).id();
        groups.create(new TransactionGroupRequest("C vacío"));
        groups.addTransactions(old, List.of(expense("Uno", "10.00", DAY.minusMonths(3))));
        groups.addTransactions(recent, List.of(expense("Dos", "10.00", DAY)));

        assertThat(groups.findAll()).extracting(TransactionGroupResponse::name).containsExactly("B reciente", "A antiguo", "C vacío");
    }

    private Long expense(String description, String amount, LocalDate date) {
        return transactions.create(new TransactionRequest(TransactionType.EXPENSE, new BigDecimal(amount), null, date,
                description, null, null, null, null, null, null)).id();
    }
}
