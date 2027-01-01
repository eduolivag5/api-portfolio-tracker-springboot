package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.SyncVersionResponse;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;
import com.eduoliva.portfolioapi.entity.BaseEntity;
import com.eduoliva.portfolioapi.entity.Budget;
import com.eduoliva.portfolioapi.entity.BudgetRule;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.CryptoAsset;
import com.eduoliva.portfolioapi.entity.CryptoTransaction;
import com.eduoliva.portfolioapi.entity.ExchangeRate;
import com.eduoliva.portfolioapi.entity.InvestmentAsset;
import com.eduoliva.portfolioapi.entity.InvestmentTransaction;
import com.eduoliva.portfolioapi.entity.MonthlySummary;
import com.eduoliva.portfolioapi.entity.PlannedMovement;
import com.eduoliva.portfolioapi.entity.RecurringInvestment;
import com.eduoliva.portfolioapi.entity.RecurringTransaction;
import com.eduoliva.portfolioapi.entity.RecurringTransfer;
import com.eduoliva.portfolioapi.entity.Transaction;
import com.eduoliva.portfolioapi.entity.TransactionGroup;
import com.eduoliva.portfolioapi.entity.Transfer;
import com.eduoliva.portfolioapi.entity.VacationPlan;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * Version de los datos para que la web sepa si algo ha cambiado (en otro dispositivo, un recurrente que se ha
 * apuntado solo, un precio actualizado...) sin descargarlo todo: si la version no cambia, no hace falta recargar.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SyncService {

    /** Datos que se ven en la web (no las passkeys ni los dispositivos de confianza). */
    private static final List<Class<? extends BaseEntity>> SYNCED = List.of(
            Account.class, AccountBalanceSnapshot.class, Budget.class, BudgetRule.class, Category.class, CryptoAsset.class,
            CryptoTransaction.class, ExchangeRate.class, InvestmentAsset.class, InvestmentTransaction.class,
            MonthlySummary.class, PlannedMovement.class, VacationPlan.class, RecurringInvestment.class, RecurringTransaction.class, RecurringTransfer.class, Transaction.class, TransactionGroup.class, Transfer.class);

    private final EntityManager em;

    /**
     * Por cada tabla, cuantas filas hay y la ultima modificacion: un alta o un cambio mueven la fecha y un borrado,
     * el numero. La huella de todo eso es la version.
     */
    public SyncVersionResponse version() {
        StringBuilder state = new StringBuilder();
        for (Class<? extends BaseEntity> entity : SYNCED) {
            Object[] row = em.createQuery("select count(e), max(e.updatedAt) from " + entity.getSimpleName() + " e", Object[].class)
                    .getSingleResult();
            state.append(entity.getSimpleName()).append(':').append(row[0]).append(':').append(row[1]).append(';');
        }
        return new SyncVersionResponse(fingerprint(state.toString()));
    }

    private static String fingerprint(String state) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(state.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
