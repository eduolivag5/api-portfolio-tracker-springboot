package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.*;
import com.eduoliva.portfolioapi.entity.enums.*;
import com.eduoliva.portfolioapi.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** El saldo actual de las cuentas se mantiene solo con los movimientos y traspasos posteriores al ultimo saldo anotado. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AccountBalanceTests {

    private static final LocalDate TODAY = LocalDate.now();
    private static final LocalDate YESTERDAY = TODAY.minusDays(1);

    @Autowired AccountService accounts;
    @Autowired TransactionService transactions;
    @Autowired TransferService transfers;

    @Test
    void movementsAfterTheRecordedBalanceUpdateIt() {
        Long account = account("Nomina", AccountType.CHECKING, "1000"); // Anota el saldo de hoy
        assertThat(balance(account)).isEqualByComparingTo("1000");

        Long groceries = movement(TransactionType.EXPENSE, "50", TODAY, account);
        movement(TransactionType.INCOME, "200", TODAY, account);
        assertThat(balance(account)).isEqualByComparingTo("1150");

        // Anterior al saldo anotado: ya estaba incluido en el
        movement(TransactionType.EXPENSE, "999", YESTERDAY, account);
        assertThat(balance(account)).isEqualByComparingTo("1150");

        transactions.update(groceries, request(TransactionType.EXPENSE, "80", TODAY, account));
        assertThat(balance(account)).isEqualByComparingTo("1120");

        transactions.delete(groceries);
        assertThat(balance(account)).isEqualByComparingTo("1200");

        // Al anotar un saldo nuevo se parte de el
        accounts.updateBalance(account, new BalanceUpdateRequest(dec("500"), TODAY, null));
        assertThat(balance(account)).isEqualByComparingTo("500");
        movement(TransactionType.EXPENSE, "20", TODAY, account);
        assertThat(balance(account)).isEqualByComparingTo("480");
    }

    @Test
    void movingAMovementToAnotherAccountUpdatesBoth() {
        Long first = account("Primera", AccountType.CHECKING, "100");
        Long second = account("Segunda", AccountType.SHARED, "100");
        Long id = movement(TransactionType.EXPENSE, "30", TODAY.plusDays(1), first);
        assertThat(balance(first)).isEqualByComparingTo("70");

        transactions.update(id, request(TransactionType.EXPENSE, "30", TODAY.plusDays(1), second));
        assertThat(balance(first)).isEqualByComparingTo("100");
        assertThat(balance(second)).isEqualByComparingTo("70");
    }

    @Test
    void transfersAndCreditCardsMoveTheBalance() {
        Long checking = account("Corriente", AccountType.CHECKING, "1000");
        Long card = account("Tarjeta", AccountType.CREDIT_CARD, "0");
        movement(TransactionType.EXPENSE, "120", TODAY.plusDays(1), card);
        assertThat(balance(card)).isEqualByComparingTo("120"); // Se debe mas

        Long payment = transfers.create(new TransferRequest(checking, card, dec("120"), null, null,
                TODAY.plusDays(1), null, null)).id();
        assertThat(balance(checking)).isEqualByComparingTo("880");
        assertThat(balance(card)).isEqualByComparingTo("0");

        transfers.delete(payment);
        assertThat(balance(checking)).isEqualByComparingTo("1000");
        assertThat(balance(card)).isEqualByComparingTo("120");
    }

    private BigDecimal balance(Long account) {
        return accounts.findById(account).currentBalance();
    }

    private Long account(String name, AccountType type, String balance) {
        return accounts.create(new AccountRequest(name, type, null, null, dec(balance), null, null, null, null,
                null, null, null, null, null)).id();
    }

    private Long movement(TransactionType type, String amount, LocalDate date, Long account) {
        return transactions.create(request(type, amount, date, account)).id();
    }

    private static TransactionRequest request(TransactionType type, String amount, LocalDate date, Long account) {
        return new TransactionRequest(type, dec(amount), null, date, "Movimiento", null, account,
                PaymentMethod.CARD, null, null, null);
    }

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }
}
