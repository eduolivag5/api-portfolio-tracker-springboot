package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Movimiento (ingreso o gasto)")
public record TransactionResponse(
        Long id,
        TransactionType type,
        BigDecimal amount,
        String currency,
        LocalDate transactionDate,
        String description,
        Long categoryId,
        String categoryName,
        Long accountId,
        String accountName,
        PaymentMethod paymentMethod,
        String counterparty,
        @Schema(description = "Id del gasto que devuelve este ingreso. `null` si no es una devolucion") Long reimbursedTransactionId,
        @Schema(description = "Lo que otros han devuelto de este gasto", example = "60.00") BigDecimal reimbursedAmount,
        @Schema(description = "Importe que cuenta en los totales: en un gasto, lo que queda tras las devoluciones; en una devolucion, 0", example = "20.00") BigDecimal netAmount,
        @Schema(description = "Id del recurrente que lo genero. `null` si se creo a mano") Long recurringTransactionId,
        String notes,
        @Schema(description = "Id del grupo en el que esta. `null` si no esta en ninguno") Long groupId,
        @Schema(description = "Nombre del grupo", example = "Viaje Alemania") String groupName
) {
    /** @param reimbursed suma de las devoluciones vinculadas a este movimiento */
    public static TransactionResponse from(Transaction t, BigDecimal reimbursed) {
        Transaction expense = t.getReimbursedTransaction();
        Category c = t.getCategory();
        Account a = t.getAccount();
        return new TransactionResponse(t.getId(), t.getType(), t.getAmount(), t.getCurrency(),
                t.getTransactionDate(), t.getDescription(),
                c != null ? c.getId() : null, c != null ? c.getName() : null,
                a != null ? a.getId() : null, a != null ? a.getName() : null,
                t.getPaymentMethod(), t.getCounterparty(), expense != null ? expense.getId() : null, reimbursed,
                expense != null ? BigDecimal.ZERO : t.getAmount().subtract(reimbursed),
                t.getRecurringTransaction() != null ? t.getRecurringTransaction().getId() : null,
                t.getNotes(),
                t.getTransactionGroup() != null ? t.getTransactionGroup().getId() : null,
                t.getTransactionGroup() != null ? t.getTransactionGroup().getName() : null);
    }
}
