package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.*;
import com.eduoliva.portfolioapi.entity.enums.*;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Traspasos fijos y recurrentes creados a partir de un movimiento o traspaso ya apuntado. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RecurringTransferTests {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired AccountService accounts;
    @Autowired TransferService transfers;
    @Autowired TransactionService transactions;
    @Autowired RecurringTransferService recurringTransfers;
    @Autowired RecurringTransactionService recurring;

    @Test
    void recurringTransferGeneratesTransfersThatMoveMoneyWithoutDuplicates() {
        Long checking = account("Corriente", "1000");
        Long savings = account("Ahorro", "0");
        // Empezo hace un año: solo fija el dia, no crea los traspasos pasados
        RecurringTransferResponse created = recurringTransfers.create(new RecurringTransferRequest(checking, savings,
                dec("300"), "Ahorro mensual", Frequency.MONTHLY, TODAY.minusYears(1), null, null, null, null));
        assertThat(created.nextDate()).isEqualTo(TODAY);
        assertThat(created.monthlyAmount()).isEqualByComparingTo("300");
        assertThat(created.annualAmount()).isEqualByComparingTo("3600");

        assertThat(recurringTransfers.generateDue()).singleElement().satisfies(t -> {
            assertThat(t.recurringTransferId()).isEqualTo(created.id());
            assertThat(t.transferDate()).isEqualTo(TODAY);
            assertThat(t.description()).isEqualTo("Ahorro mensual");
        });
        assertThat(recurringTransfers.generateDue()).isEmpty();
        assertThat(accounts.findById(checking).currentBalance()).isEqualByComparingTo("700");
        assertThat(accounts.findById(savings).currentBalance()).isEqualByComparingTo("300");
        assertThat(recurringTransfers.findById(created.id()).nextDate()).isEqualTo(TODAY.minusYears(1).plusMonths(13));
    }

    @Test
    void anExistingTransferCanBeTheFirstRepetition() {
        Long checking = account("Corriente", "1000");
        Long savings = account("Ahorro", "0");
        Long first = transfers.create(new TransferRequest(checking, savings, dec("100"), null, null, TODAY, null, null)).id();

        RecurringTransferResponse created = recurringTransfers.create(new RecurringTransferRequest(checking, savings,
                dec("100"), null, Frequency.WEEKLY, TODAY, null, null, null, first));

        assertThat(created.nextDate()).isEqualTo(TODAY.plusWeeks(1));
        assertThat(recurringTransfers.generateDue()).isEmpty();
        assertThat(transfers.findById(first).recurringTransferId()).isEqualTo(created.id());
        assertThat(recurringTransfers.upcoming(15)).hasSize(2);
        // Un traspaso solo puede ser de un traspaso fijo
        assertThatThrownBy(() -> recurringTransfers.create(new RecurringTransferRequest(checking, savings,
                dec("100"), null, Frequency.WEEKLY, TODAY, null, null, null, first)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void recurringTransferNeedsTwoDifferentAccounts() {
        Long checking = account("Corriente", "1000");
        assertThatThrownBy(() -> recurringTransfers.create(new RecurringTransferRequest(checking, checking,
                dec("1"), null, Frequency.MONTHLY, TODAY, null, null, null, null)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void anExistingTransactionCanBeTheFirstRepetitionOfARecurringOne() {
        Long checking = account("Corriente", "1000");
        Long netflix = transactions.create(new TransactionRequest(TransactionType.EXPENSE, dec("12.99"), null, TODAY,
                "Netflix", null, checking, PaymentMethod.CARD, null, null, null)).id();

        RecurringTransactionResponse created = recurring.create(new RecurringTransactionRequest(TransactionType.EXPENSE,
                dec("12.99"), null, "Netflix", Frequency.MONTHLY, TODAY, null, true, null, null, checking, null, netflix));

        assertThat(created.nextDate()).isEqualTo(TODAY.plusMonths(1));
        assertThat(created.lastGeneratedDate()).isEqualTo(TODAY);
        assertThat(recurring.generateDue()).isEmpty();
        assertThat(transactions.findById(netflix).recurringTransactionId()).isEqualTo(created.id());
        // Un ingreso no puede ser la primera repeticion de un gasto
        Long salary = transactions.create(new TransactionRequest(TransactionType.INCOME, dec("2000"), null, TODAY,
                "Nomina", null, checking, null, null, null, null)).id();
        assertThatThrownBy(() -> recurring.create(new RecurringTransactionRequest(TransactionType.EXPENSE,
                dec("2000"), null, "Nomina", Frequency.MONTHLY, TODAY, null, false, null, null, null, null, salary)))
                .isInstanceOf(BusinessException.class);
    }

    private Long account(String name, String balance) {
        return accounts.create(new AccountRequest(name, AccountType.CHECKING, null, null, dec(balance), null, null, null,
                null, null, null, null, null, null)).id();
    }

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }
}
