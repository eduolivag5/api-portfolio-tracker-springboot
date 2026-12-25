package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.ConversionResponse;
import com.eduoliva.portfolioapi.dto.ExchangeRateRequest;
import com.eduoliva.portfolioapi.dto.ExchangeRateResponse;
import com.eduoliva.portfolioapi.entity.ExchangeRate;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.ExchangeRateRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;

@Service
@Transactional
public class ExchangeRateService {

    private final ExchangeRateRepository rateRepository;
    private final String baseCurrency;

    public ExchangeRateService(ExchangeRateRepository rateRepository,
                               @Value("${app.base-currency:EUR}") String baseCurrency) {
        this.rateRepository = rateRepository;
        this.baseCurrency = baseCurrency;
    }

    public String getBaseCurrency() {
        return baseCurrency;
    }

    public CurrencyConverter converter() {
        return new CurrencyConverter(baseCurrency, currency -> {
            TreeMap<LocalDate, BigDecimal> rates = new TreeMap<>();
            rateRepository.findByCurrencyOrderByRateDateAsc(currency)
                    .forEach(r -> rates.put(r.getRateDate(), r.getRate()));
            return rates;
        });
    }

    @Transactional(readOnly = true)
    public List<ExchangeRateResponse> latest() {
        return rateRepository.findLatest().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ExchangeRateResponse> history(String currency) {
        return rateRepository.findByCurrencyOrderByRateDateAsc(currency).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ConversionResponse convert(BigDecimal amount, String from, String to, LocalDate date) {
        LocalDate day = date != null ? date : LocalDate.now();
        BigDecimal result = converter().convert(amount, from, to, day).setScale(2, RoundingMode.HALF_UP);
        return new ConversionResponse(amount, from, to, day, result);
    }

    /** Guarda el tipo de una divisa en una fecha (hoy por defecto). Si ya habia uno ese dia, lo sustituye. */
    public ExchangeRateResponse save(String currency, BigDecimal rate, LocalDate date) {
        if (currency.equals(baseCurrency)) {
            throw new BusinessException(baseCurrency + " es la moneda base: su tipo de cambio siempre es 1");
        }
        LocalDate day = date != null ? date : LocalDate.now();
        ExchangeRate entity = rateRepository.findByCurrencyAndRateDate(currency, day).orElseGet(() -> {
            ExchangeRate e = new ExchangeRate();
            e.setCurrency(currency);
            e.setRateDate(day);
            return e;
        });
        entity.setRate(rate);
        return toResponse(rateRepository.save(entity));
    }

    /** Guarda varios tipos a la vez: o se guardan todos o ninguno. */
    public List<ExchangeRateResponse> saveAll(List<ExchangeRateRequest> requests) {
        return requests.stream().map(r -> save(r.currency(), r.rate(), r.date())).toList();
    }

    public void delete(Long id) {
        rateRepository.delete(rateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tipo de cambio", id)));
    }

    private ExchangeRateResponse toResponse(ExchangeRate e) {
        return ExchangeRateResponse.from(e, baseCurrency);
    }
}
