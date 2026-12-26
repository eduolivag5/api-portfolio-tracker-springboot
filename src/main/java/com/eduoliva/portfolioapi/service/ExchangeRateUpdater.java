package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.entity.CryptoAsset;
import com.eduoliva.portfolioapi.entity.CryptoTransaction;
import com.eduoliva.portfolioapi.repository.CryptoAssetRepository;
import com.eduoliva.portfolioapi.repository.CryptoTransactionRepository;
import com.eduoliva.portfolioapi.repository.ExchangeRateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Descarga y guarda los tipos de cambio que hacen falta (los de las divisas de {@code app.exchange-rates.currencies},
 * los de los precios de las criptomonedas y los del dia de cada operacion cripto en otra divisa), para que los
 * importes en USD se pasen solos a la moneda base. Nunca sustituye un tipo ya guardado (p. ej. uno puesto a mano).
 * Se desactiva con {@code app.exchange-rates.auto=false}.
 */
@Service
@Transactional
public class ExchangeRateUpdater {

    private static final Logger log = LoggerFactory.getLogger(ExchangeRateUpdater.class);
    /** Tras un fallo del servicio, no se vuelve a intentar con esa divisa durante este tiempo. */
    private static final Duration RETRY_AFTER = Duration.ofMinutes(10);

    private final ExchangeRateClient client;
    private final ExchangeRateService rateService;
    private final ExchangeRateRepository rateRepository;
    private final CryptoAssetRepository assetRepository;
    private final CryptoTransactionRepository transactionRepository;
    private final boolean enabled;
    private final List<String> currencies;
    private final Map<String, Instant> failedAt = new ConcurrentHashMap<>();

    public ExchangeRateUpdater(ExchangeRateClient client, ExchangeRateService rateService,
                               ExchangeRateRepository rateRepository, CryptoAssetRepository assetRepository,
                               CryptoTransactionRepository transactionRepository,
                               @Value("${app.exchange-rates.auto:true}") boolean enabled,
                               @Value("${app.exchange-rates.currencies:USD}") List<String> currencies) {
        this.client = client;
        this.rateService = rateService;
        this.rateRepository = rateRepository;
        this.assetRepository = assetRepository;
        this.transactionRepository = transactionRepository;
        this.enabled = enabled;
        this.currencies = currencies;
    }

    /**
     * Se asegura de que haya un tipo de {@code currency} para ese dia (hoy como maximo); si no, lo descarga.
     * Si el servicio falla, no lanza error: los calculos usan el tipo guardado mas cercano.
     */
    public void ensure(String currency, LocalDate date) {
        String base = rateService.getBaseCurrency();
        if (!enabled || currency == null || currency.equals(base) || !currency.matches("[A-Z]{3}")) {
            return;
        }
        LocalDate today = LocalDate.now();
        LocalDate day = date == null || date.isAfter(today) ? today : date;
        if (rateRepository.findByCurrencyAndRateDate(currency, day).isPresent()) {
            return;
        }
        Instant failed = failedAt.get(currency);
        if (failed != null && failed.plus(RETRY_AFTER).isAfter(Instant.now())) {
            return;
        }
        try {
            BigDecimal rate = client.rate(currency, base, day);
            if (rate != null && rate.signum() > 0) {
                rateService.save(currency, rate, day);
            }
        } catch (Exception e) {
            failedAt.put(currency, Instant.now());
            log.warn("No se pudo descargar el tipo de cambio {}/{} del {}: {}", currency, base, day, e.getMessage());
        }
    }

    /** Tipo de hoy de cada divisa en uso y, si faltan, los de los dias de las operaciones cripto. */
    public void updateAll() {
        if (!enabled) {
            return;
        }
        LocalDate today = LocalDate.now();
        Set<String> inUse = new LinkedHashSet<>(currencies);
        assetRepository.findAll().stream().map(CryptoAsset::getPriceCurrency).forEach(inUse::add);
        List<CryptoTransaction> txs = transactionRepository.findAll();
        txs.forEach(t -> inUse.add(t.getFiatCurrency()));
        inUse.forEach(c -> ensure(c, today));
        txs.stream()
                .flatMap(t -> Stream.concat(Stream.of(t.getFiatCurrency(), t.getAsset().getPriceCurrency()), currencies.stream())
                        .map(c -> new Day(c, t.getTransactionDate().toLocalDate())))
                .distinct()
                .forEach(d -> ensure(d.currency(), d.date()));
    }

    private record Day(String currency, LocalDate date) {
    }
}
