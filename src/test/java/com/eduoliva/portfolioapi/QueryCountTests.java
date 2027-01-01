package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.AccountRequest;
import com.eduoliva.portfolioapi.dto.BalanceUpdateRequest;
import com.eduoliva.portfolioapi.dto.CategoryRequest;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.service.AccountService;
import com.eduoliva.portfolioapi.service.CategoryService;
import com.eduoliva.portfolioapi.service.NetWorthService;
import com.eduoliva.portfolioapi.service.TransactionService;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Numero de consultas SQL de las peticiones mas pesadas: no debe crecer con el numero de cuentas, meses o movimientos
 * (cada consulta es un viaje a la base de datos).
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@ActiveProfiles("test")
@Transactional
class QueryCountTests {

    private static final YearMonth THIS_MONTH = YearMonth.now();

    @Autowired AccountService accounts;
    @Autowired CategoryService categories;
    @Autowired TransactionService transactions;
    @Autowired NetWorthService netWorth;
    @Autowired EntityManager em;

    private Statistics stats;

    @BeforeEach
    void setUp() {
        stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
    }

    @Test
    void netWorthEvolutionDoesNotQueryPerAccountAndMonth() {
        for (int i = 0; i < 10; i++) {
            Long id = account("Cuenta " + i);
            for (int m = 11; m >= 1; m--) {
                accounts.updateBalance(id, new BalanceUpdateRequest(new BigDecimal(1000 + i * 10 + m),
                        THIS_MONTH.minusMonths(m).atEndOfMonth(), null));
            }
        }

        long queries = measure(() -> netWorth.evolution(12, 12));

        System.out.println("Consultas de la evolucion del patrimonio: " + queries);
        // 15 de antes + 2 de los recurrentes y traspasos fijos programados (para la prevision de cada cuenta): no
        // depende del numero de cuentas
        assertThat(queries).isLessThanOrEqualTo(17);
    }

    @Test
    void transactionListDoesNotQueryPerCategoryOrAccount() {
        List<Long> categoryIds = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            categoryIds.add(categories.create(new CategoryRequest("Categoria " + i, TransactionType.EXPENSE, null, null)).id());
        }
        List<Long> accountIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            accountIds.add(account("Cuenta " + i));
        }
        for (int i = 0; i < 60; i++) {
            transactions.create(new TransactionRequest(TransactionType.EXPENSE, new BigDecimal("10"), null,
                    LocalDate.now().minusDays(i % 28), "Gasto " + i, categoryIds.get(i % 10), accountIds.get(i % 5),
                    null, null, null, null));
        }

        long queries = measure(() -> transactions.search(null, null, null, null, null, null));

        System.out.println("Consultas de la lista de movimientos: " + queries);
        assertThat(queries).isLessThanOrEqualTo(5);
    }

    /** Consultas que hace {@code action} con la sesion vacia, como en una peticion real. */
    private long measure(Runnable action) {
        em.flush();
        em.clear();
        stats.clear();
        action.run();
        return stats.getPrepareStatementCount();
    }

    private Long account(String name) {
        return accounts.create(new AccountRequest(name, AccountType.CHECKING, null, null, new BigDecimal("1000"), null, null,
                null, null, null, null, null, null, null)).id();
    }
}
