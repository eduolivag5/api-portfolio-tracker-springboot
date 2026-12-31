package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CryptoTransactionRequest;
import com.eduoliva.portfolioapi.dto.InvestmentTransactionRequest;
import com.eduoliva.portfolioapi.dto.RecurringInvestmentRequest;
import com.eduoliva.portfolioapi.dto.RecurringInvestmentResponse;
import com.eduoliva.portfolioapi.entity.CryptoAsset;
import com.eduoliva.portfolioapi.entity.InvestmentAsset;
import com.eduoliva.portfolioapi.entity.RecurringInvestment;
import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;
import com.eduoliva.portfolioapi.entity.enums.InvestmentTransactionType;
import com.eduoliva.portfolioapi.entity.enums.TradeSide;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.CryptoAssetRepository;
import com.eduoliva.portfolioapi.repository.InvestmentAssetRepository;
import com.eduoliva.portfolioapi.repository.RecurringInvestmentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Compras y ventas recurrentes de cripto, acciones, ETF y fondos. Cuando llega su fecha se apunta la operacion al
 * precio de ese dia (el actual si es hoy; si se ha quedado atrasada, el cierre de aquel dia) y se calcula la siguiente.
 *
 * <p>Cada operacion se apunta en su propia transaccion: si una no se puede (p. ej. se vende mas de lo que hay), la
 * recurrente se pone en pausa con el motivo y las demas siguen.
 */
@Slf4j
@Service
public class RecurringInvestmentService {

    /** Hora a la que se apuntan las operaciones de cripto (las de acciones y fondos solo llevan fecha). */
    private static final LocalTime CRYPTO_TIME = LocalTime.of(9, 0);
    private static final String NOTE = "Recurrente";

    private final RecurringInvestmentRepository repository;
    private final CryptoAssetRepository cryptoAssets;
    private final InvestmentAssetRepository investmentAssets;
    private final CryptoTransactionService cryptoTransactions;
    private final InvestmentTransactionService investmentTransactions;
    private final CryptoPriceService cryptoPrices;
    private final InvestmentPriceService investmentPrices;
    private final CryptoEvolutionService cryptoHistory;
    private final InvestmentEvolutionService investmentHistory;
    private final ExchangeRateService exchangeRateService;
    private final TransactionTemplate newTransaction;

    public RecurringInvestmentService(RecurringInvestmentRepository repository, CryptoAssetRepository cryptoAssets,
                                      InvestmentAssetRepository investmentAssets, CryptoTransactionService cryptoTransactions,
                                      InvestmentTransactionService investmentTransactions, CryptoPriceService cryptoPrices,
                                      InvestmentPriceService investmentPrices, CryptoEvolutionService cryptoHistory,
                                      InvestmentEvolutionService investmentHistory, ExchangeRateService exchangeRateService,
                                      PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.cryptoAssets = cryptoAssets;
        this.investmentAssets = investmentAssets;
        this.cryptoTransactions = cryptoTransactions;
        this.investmentTransactions = investmentTransactions;
        this.cryptoPrices = cryptoPrices;
        this.investmentPrices = investmentPrices;
        this.cryptoHistory = cryptoHistory;
        this.investmentHistory = investmentHistory;
        this.exchangeRateService = exchangeRateService;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ---------- Altas, cambios y bajas ----------

    @Transactional(readOnly = true)
    public List<RecurringInvestmentResponse> findAll() {
        return repository.findAllByOrderByNextDateAscIdAsc().stream().map(RecurringInvestmentResponse::from).toList();
    }

    /** Crea la recurrente y, si su primera fecha es hoy o ya ha pasado, apunta ya las operaciones que tocan. */
    public RecurringInvestmentResponse create(RecurringInvestmentRequest request) {
        Long id = newTransaction.execute(status -> {
            RecurringInvestment r = new RecurringInvestment();
            apply(r, request);
            return repository.save(r).getId();
        });
        generate(id);
        return response(id);
    }

    public RecurringInvestmentResponse update(Long id, RecurringInvestmentRequest request) {
        newTransaction.executeWithoutResult(status -> apply(getEntity(id), request));
        generate(id);
        return response(id);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(getEntity(id));
    }

    private RecurringInvestmentResponse response(Long id) {
        return newTransaction.execute(status -> RecurringInvestmentResponse.from(getEntity(id)));
    }

    private void apply(RecurringInvestment r, RecurringInvestmentRequest request) {
        if ((request.cryptoAssetId() == null) == (request.investmentAssetId() == null)) {
            throw new BusinessException("Elige una cripto o una accion, ETF o fondo");
        }
        if ((request.amount() == null) == (request.quantity() == null)) {
            throw new BusinessException("Indica un importe o una cantidad (solo uno de los dos)");
        }
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new BusinessException("La fecha de fin no puede ser anterior a la de inicio");
        }
        if (request.cryptoAssetId() != null) {
            CryptoAsset asset = cryptoAssets.findById(request.cryptoAssetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Cripto", request.cryptoAssetId()));
            r.setCryptoAsset(asset);
            r.setInvestmentAsset(null);
            String currency = request.currency() != null ? request.currency() : exchangeRateService.getBaseCurrency();
            if (!currency.equals("EUR") && !currency.equals("USD")) {
                throw new BusinessException("La moneda debe ser EUR o USD");
            }
            r.setCurrency(currency);
        } else {
            InvestmentAsset asset = investmentAssets.findById(request.investmentAssetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Activo de inversion", request.investmentAssetId()));
            r.setInvestmentAsset(asset);
            r.setCryptoAsset(null);
            // Las operaciones de acciones y fondos van en su moneda de cotizacion
            r.setCurrency(asset.getCurrency());
        }
        boolean scheduleChanged = r.getId() == null || r.getFrequency() != request.frequency()
                || !request.startDate().equals(r.getStartDate()) || !java.util.Objects.equals(request.endDate(), r.getEndDate());
        r.setSide(request.side());
        r.setAmount(request.amount());
        r.setQuantity(request.quantity());
        r.setFee(request.fee());
        r.setPlatform(request.platform());
        r.setFrequency(request.frequency());
        r.setStartDate(request.startDate());
        r.setEndDate(request.endDate());
        r.setNotes(request.notes());
        boolean active = request.active() == null || request.active();
        if (active && !r.isActive()) {
            // Al reanudarla se olvida el motivo de la pausa
            r.setLastError(null);
        }
        r.setActive(active);
        if (scheduleChanged) {
            // Las fechas ya apuntadas no se repiten: se sigue desde la ultima generada
            LocalDate from = r.getLastGeneratedDate() != null && r.getLastGeneratedDate().isAfter(request.startDate().minusDays(1))
                    ? r.getLastGeneratedDate().plusDays(1) : request.startDate();
            r.setNextDate(r.occurrenceOnOrAfter(from));
        }
    }

    // ---------- Generacion ----------

    /** Apunta las operaciones vencidas de todas las recurrentes activas (al arrancar y cada noche). */
    public void generateDue() {
        List<Long> due = newTransaction.execute(status -> repository.findByActiveTrueAndNextDateLessThanEqual(LocalDate.now())
                .stream().map(RecurringInvestment::getId).toList());
        if (due == null || due.isEmpty()) {
            return;
        }
        refreshPrices();
        due.forEach(this::generate);
    }

    /** Precios al dia antes de apuntar las operaciones de hoy (si falla, se usan los ultimos guardados). */
    private void refreshPrices() {
        try {
            cryptoPrices.refresh(false);
        } catch (Exception e) {
            log.warn("No se pudieron actualizar los precios cripto: {}", e.getMessage());
        }
        try {
            investmentPrices.refresh(false);
        } catch (Exception e) {
            log.warn("No se pudieron actualizar los precios de acciones y fondos: {}", e.getMessage());
        }
    }

    /** Apunta las operaciones vencidas de una recurrente, cada una en su transaccion. */
    private void generate(Long id) {
        LocalDate today = LocalDate.now();
        for (int guard = 0; guard < 1000; guard++) {
            Boolean more;
            try {
                more = newTransaction.execute(status -> generateNext(id, today));
            } catch (BusinessException e) {
                // No se pudo apuntar (p. ej. no hay suficiente para vender): se pone en pausa con el motivo
                newTransaction.executeWithoutResult(status -> {
                    RecurringInvestment r = getEntity(id);
                    r.setActive(false);
                    r.setLastError(e.getMessage().length() > 500 ? e.getMessage().substring(0, 500) : e.getMessage());
                });
                log.warn("Recurrente de inversion {} en pausa: {}", id, e.getMessage());
                return;
            }
            if (more == null || !more) {
                return;
            }
        }
    }

    /** Apunta la siguiente operacion si ya le toca. Devuelve si se apunto (y puede haber mas). */
    private boolean generateNext(Long id, LocalDate today) {
        RecurringInvestment r = getEntity(id);
        LocalDate date = r.getNextDate();
        if (!r.isActive() || date == null || date.isAfter(today)) {
            return false;
        }
        BigDecimal price = priceOn(r, date, today);
        if (price == null || price.signum() <= 0) {
            // Sin precio de ese dia todavia: se reintenta en la siguiente pasada
            log.warn("Recurrente de inversion {}: sin precio para el {}", id, date);
            return false;
        }
        BigDecimal quantity = r.getQuantity() != null ? r.getQuantity()
                : r.getAmount().divide(price, r.getCryptoAsset() != null ? 12 : 8, RoundingMode.DOWN);
        if (quantity.signum() <= 0) {
            throw new BusinessException("El importe es demasiado pequeño para comprar o vender algo al precio de " + price);
        }
        if (r.getCryptoAsset() != null) {
            CryptoAsset asset = r.getCryptoAsset();
            cryptoTransactions.create(new CryptoTransactionRequest(asset.getId(),
                    r.getSide() == TradeSide.BUY ? CryptoTransactionType.BUY : CryptoTransactionType.SELL,
                    quantity, price.setScale(10, RoundingMode.HALF_UP), r.getCurrency(), r.getFee(),
                    r.getFee() != null ? r.getCurrency() : null, date.atTime(CRYPTO_TIME), r.getPlatform(), null, NOTE));
        } else {
            InvestmentAsset asset = r.getInvestmentAsset();
            investmentTransactions.create(new InvestmentTransactionRequest(asset.getId(),
                    r.getSide() == TradeSide.BUY ? InvestmentTransactionType.BUY : InvestmentTransactionType.SELL,
                    quantity, price.setScale(6, RoundingMode.HALF_UP), null, r.getFee(), null, date, null, NOTE));
        }
        r.setLastGeneratedDate(date);
        r.setNextDate(r.occurrenceOnOrAfter(date.plusDays(1)));
        r.setLastError(null);
        return true;
    }

    /** Precio de un dia en la moneda de la recurrente: hoy, el actual; antes, el cierre de aquel dia (o, sin historico, el actual). */
    private BigDecimal priceOn(RecurringInvestment r, LocalDate date, LocalDate today) {
        CurrencyConverter converter = exchangeRateService.converter();
        if (r.getCryptoAsset() != null) {
            CryptoAsset asset = r.getCryptoAsset();
            BigDecimal close = date.isBefore(today) ? cryptoHistory.closeOn(asset, date, r.getCurrency()) : null;
            if (close != null) {
                return close;
            }
            return asset.getCurrentPrice() == null ? null
                    : converter.convert(asset.getCurrentPrice(), asset.getPriceCurrency(), r.getCurrency(), today);
        }
        InvestmentAsset asset = r.getInvestmentAsset();
        BigDecimal close = date.isBefore(today) ? investmentHistory.closeOn(asset, date) : null;
        return close != null ? close : asset.getCurrentPrice();
    }

    private RecurringInvestment getEntity(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Operacion recurrente", id));
    }
}
