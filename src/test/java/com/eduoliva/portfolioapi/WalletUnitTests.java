package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.exception.InvalidCredentialsException;
import com.eduoliva.portfolioapi.exception.TooManyLoginAttemptsException;
import com.eduoliva.portfolioapi.security.WalletKeyVerifier;
import com.eduoliva.portfolioapi.security.WalletProperties;
import com.eduoliva.portfolioapi.service.WalletCards;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Piezas del registro de Cartera que no necesitan la base de datos. */
class WalletUnitTests {

    private static final String KEY = "clave-de-prueba-cartera";
    private static final String HASH = "d0f0c4da5d33ccac6279b88033661923a771e839ffe4915b49e67e619be24a28";

    @Test
    void amountsInEveryIphoneFormat() {
        assertMoney("12,34 €", "12.34", "EUR");
        assertMoney("€12.34", "12.34", "EUR");
        assertMoney("1.234,56 €", "1234.56", "EUR");
        assertMoney("€1,234.56", "1234.56", "EUR");
        assertMoney("12,5", "12.5", "EUR");
        assertMoney("1.234 €", "1234", "EUR");
        assertMoney("$5.00", "5.00", "USD");
        assertMoney("-7,20 €", "7.20", "EUR");
        assertThatThrownBy(() -> WalletCards.parseAmount("0,00 €")).hasMessageContaining("no válido");
        assertThatThrownBy(() -> WalletCards.parseAmount("abc")).hasMessageContaining("no válido");
    }

    @Test
    void merchantsAreCleanedUp() {
        assertThat(WalletCards.cleanMerchant("MERCADONA 1234 ALBACETE")).isEqualTo("Mercadona Albacete");
        assertThat(WalletCards.cleanMerchant("AMZN Mktp ES*AB12CD34")).isEqualTo("AMZN Mktp ES");
        assertThat(WalletCards.cleanMerchant("BAR DE LA ESQUINA, S.L.")).isEqualTo("Bar de la Esquina");
        assertThat(WalletCards.cleanMerchant("100 Montaditos")).isEqualTo("100 Montaditos");
        assertThat(WalletCards.cleanMerchant("  Zara  ")).isEqualTo("Zara");
        assertThat(WalletCards.cleanMerchant("123456")).isNull();
    }

    @Test
    void withoutAConfiguredKeyTheFeatureDoesNotExist() {
        WalletKeyVerifier verifier = new WalletKeyVerifier(new WalletProperties("", 20, ZoneId.of("UTC")));
        assertThat(verifier.isEnabled()).isFalse();
        assertThatThrownBy(() -> verifier.verify(KEY)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void repeatedWrongKeysLockEverything() {
        WalletKeyVerifier verifier = new WalletKeyVerifier(new WalletProperties(HASH, 100, ZoneId.of("UTC")));
        verifier.verify(KEY);
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> verifier.verify("mala")).isInstanceOf(InvalidCredentialsException.class);
        }
        // Bloqueada: ni con la clave buena
        assertThatThrownBy(() -> verifier.verify(KEY)).isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void requestsPerMinuteAreLimited() {
        WalletKeyVerifier verifier = new WalletKeyVerifier(new WalletProperties(HASH, 3, ZoneId.of("UTC")));
        verifier.verify(KEY);
        verifier.verify(KEY);
        verifier.verify(KEY);
        assertThatThrownBy(() -> verifier.verify(KEY)).isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void aMalformedHashStopsTheApiFromStarting() {
        assertThatThrownBy(() -> new WalletKeyVerifier(new WalletProperties("no-es-un-hash", 20, ZoneId.of("UTC"))))
                .isInstanceOf(IllegalStateException.class);
    }

    private static void assertMoney(String raw, String amount, String currency) {
        WalletCards.Money money = WalletCards.parseAmount(raw);
        assertThat(money.amount()).as(raw).isEqualByComparingTo(amount);
        assertThat(money.currency()).as(raw).isEqualTo(currency);
    }
}
