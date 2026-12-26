package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.exception.ExternalServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;

/**
 * Tipos de cambio oficiales del Banco Central Europeo a traves de Frankfurter (gratuita y sin clave).
 * Su URL base se configura con {@code app.exchange-rates.url}.
 */
@Component
public class ExchangeRateClient {

    private final RestClient rest;
    private final String baseUrl;

    public ExchangeRateClient(@Value("${app.exchange-rates.url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.rest = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.baseUrl = baseUrl;
    }

    /**
     * Valor de 1 {@code from} en {@code to} en esa fecha. En fines de semana y festivos el BCE no publica:
     * devuelve el del ultimo dia habil anterior. {@code null} si no lo conoce.
     */
    public BigDecimal rate(String from, String to, LocalDate date) {
        String day = date.isBefore(LocalDate.now()) ? date.toString() : "latest";
        try {
            Response body = rest.get().uri("/{day}?base={from}&symbols={to}", day, from, to).retrieve().body(Response.class);
            return body == null || body.rates() == null ? null : body.rates().get(to);
        } catch (RestClientException e) {
            throw new ExternalServiceException("El servicio de tipos de cambio (" + baseUrl + ") no responde o ha dado error", e);
        }
    }

    record Response(String base, LocalDate date, Map<String, BigDecimal> rates) {
    }
}
