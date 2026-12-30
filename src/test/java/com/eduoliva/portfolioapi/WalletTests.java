package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.dto.AccountRequest;
import com.eduoliva.portfolioapi.dto.CategoryRequest;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.dto.TransactionResponse;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.service.AccountService;
import com.eduoliva.portfolioapi.service.CategoryService;
import com.eduoliva.portfolioapi.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pagos con Apple Pay que llegan desde el atajo del iPhone. */
@SpringBootTest(properties = {
        // SHA-256 de "clave-de-prueba-cartera"
        "app.wallet.key-hash=d0f0c4da5d33ccac6279b88033661923a771e839ffe4915b49e67e619be24a28",
        "app.wallet.max-per-minute=1000"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class WalletTests {

    private static final String KEY = "clave-de-prueba-cartera";
    private static final String URL = "/api/wallet/transactions";

    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired CategoryService categories;
    @Autowired TransactionService transactions;

    @Test
    void withoutTheWalletKeyNothingIsRecorded() throws Exception {
        mvc.perform(payment(null, "{\"amount\":\"12,34 €\",\"merchant\":\"Mercadona\"}")).andExpect(status().isUnauthorized());
        mvc.perform(payment("otra-clave", "{\"amount\":\"12,34 €\",\"merchant\":\"Mercadona\"}")).andExpect(status().isUnauthorized());
        // Un token de sesion tampoco sirve para nada mas: la clave solo abre este endpoint
        mvc.perform(post("/api/transactions").header("X-Wallet-Key", KEY).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());

        assertThat(all()).isEmpty();
    }

    @Test
    void recordsAnExpenseInTheCardsAccountWithTheMerchantsLastCategory() throws Exception {
        Long ing = accounts.create(account("ING", "ING Débito")).id();
        accounts.create(account("BBVA", "BBVA Visa"));
        Long supermarket = categories.create(new CategoryRequest("Supermercado", TransactionType.EXPENSE, null, null)).id();
        transactions.create(new TransactionRequest(TransactionType.EXPENSE, new BigDecimal("40"), null,
                LocalDate.now().minusDays(7), "Mercadona", supermarket, null, null, null, null, null));

        mvc.perform(payment(KEY, "{\"amount\":\"12,34 €\",\"merchant\":\"MERCADONA 1234 ALBACETE\",\"card\":\"ing debito\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Mercadona Albacete"))
                .andExpect(jsonPath("$.accountName").value("ING"))
                .andExpect(jsonPath("$.categoryName").value("Supermercado"))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.message").value("Apuntado: 12,34 € en Mercadona Albacete · Supermercado"));

        TransactionResponse saved = all().stream().filter(t -> t.description().equals("Mercadona Albacete")).findFirst().orElseThrow();
        assertThat(saved.type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(saved.amount()).isEqualByComparingTo("12.34");
        assertThat(saved.accountId()).isEqualTo(ing);
        assertThat(saved.paymentMethod()).isEqualTo(PaymentMethod.CARD);
        assertThat(saved.transactionDate()).isEqualTo(LocalDate.now(ZoneId.of("Europe/Madrid")));
    }

    @Test
    void theSamePaymentTwiceIsRecordedOnce() throws Exception {
        String body = "{\"amount\":\"3,50 €\",\"merchant\":\"Cafeteria Sol\"}";
        mvc.perform(payment(KEY, body)).andExpect(status().isCreated());
        mvc.perform(payment(KEY, body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));

        assertThat(all()).hasSize(1);
    }

    @Test
    void anUnknownCardStillRecordsThePaymentAndSaysSo() throws Exception {
        mvc.perform(payment(KEY, "{\"amount\":\"9.99\",\"merchant\":\"Cine Yelmo\",\"card\":\"Revolut\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountName").doesNotExist())
                .andExpect(jsonPath("$.message").value("Apuntado: 9,99 € en Cine Yelmo (la tarjeta «Revolut» no está asociada a ninguna cuenta)"));
    }

    @Test
    void invalidAmountsAreRejected() throws Exception {
        mvc.perform(payment(KEY, "{\"amount\":\"gratis\",\"merchant\":\"X\"}")).andExpect(status().isBadRequest());
        mvc.perform(payment(KEY, "{\"amount\":\"\",\"merchant\":\"X\"}")).andExpect(status().isBadRequest());
        assertThat(all()).isEmpty();
    }

    @Test
    void twoAccountsCannotShareTheSameCard() {
        accounts.create(account("ING", "ING Débito"));
        assertThatThrownBy(() -> accounts.create(account("Otra", "ing debito")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ING");
    }

    private List<TransactionResponse> all() {
        return transactions.search(null, null, null, null, null, null);
    }

    private static AccountRequest account(String name, String card) {
        return new AccountRequest(name, AccountType.CHECKING, null, null, new BigDecimal("1000"), null, null, null, null,
                null, null, null, null, null, card);
    }

    private static MockHttpServletRequestBuilder payment(String key, String json) {
        MockHttpServletRequestBuilder request = post(URL).contentType(MediaType.APPLICATION_JSON).content(json);
        return key != null ? request.header("X-Wallet-Key", key) : request;
    }
}
