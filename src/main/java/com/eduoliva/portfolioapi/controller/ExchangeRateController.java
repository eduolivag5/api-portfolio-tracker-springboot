package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.ConversionResponse;
import com.eduoliva.portfolioapi.dto.ExchangeRateRequest;
import com.eduoliva.portfolioapi.dto.ExchangeRateResponse;
import com.eduoliva.portfolioapi.dto.ExchangeRateUpdateRequest;
import com.eduoliva.portfolioapi.service.ExchangeRateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/exchange-rates")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_EXCHANGE_RATES)
public class ExchangeRateController {

    private static final String CURRENCY = "^[A-Z]{3}$";

    private final ExchangeRateService rateService;

    @Operation(summary = "Tipos de cambio actuales", description = "Ultimo tipo registrado de cada divisa respecto a la moneda base.")
    @GetMapping
    public List<ExchangeRateResponse> latest() {
        return rateService.latest();
    }

    @Operation(summary = "Historico de una divisa", description = "Todos sus tipos registrados, por fecha ascendente.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping("/{currency}/history")
    public List<ExchangeRateResponse> history(
            @Parameter(description = "Divisa (ISO 4217)", example = "USD") @PathVariable @Pattern(regexp = CURRENCY) String currency) {
        return rateService.history(currency);
    }

    @Operation(summary = "Convertir un importe",
            description = "Usa el ultimo tipo registrado en o antes de la fecha o, si no hay ninguno, el primero posterior.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping("/convert")
    public ConversionResponse convert(
            @Parameter(description = "Importe", example = "100.00") @RequestParam BigDecimal amount,
            @Parameter(description = "Divisa de origen", example = "USD") @RequestParam @Pattern(regexp = CURRENCY) String from,
            @Parameter(description = "Divisa de destino", example = "EUR") @RequestParam @Pattern(regexp = CURRENCY) String to,
            @Parameter(description = "Fecha del cambio. Por defecto, hoy")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return rateService.convert(amount, from, to, date);
    }

    @Operation(summary = "Actualizar el tipo de una divisa",
            description = "Guarda el tipo de cambio de una fecha (hoy si no se indica). Si ya habia uno ese dia, lo sustituye; los de otros dias se conservan.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @PutMapping("/{currency}")
    public ExchangeRateResponse update(
            @Parameter(description = "Divisa (ISO 4217)", example = "USD") @PathVariable @Pattern(regexp = CURRENCY) String currency,
            @Valid @RequestBody ExchangeRateUpdateRequest request) {
        return rateService.save(currency, request.rate(), request.date());
    }

    @Operation(summary = "Actualizar varios tipos a la vez",
            description = "Como la actualizacion individual, para varias divisas o fechas. Si alguno no es valido, no se guarda ninguno.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @PutMapping
    public List<ExchangeRateResponse> updateAll(@RequestBody List<@Valid ExchangeRateRequest> requests) {
        return rateService.saveAll(requests);
    }

    @Operation(summary = "Eliminar un tipo de cambio")
    @ApiResponse(responseCode = "204", description = "Tipo de cambio eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del tipo de cambio") @PathVariable Long id) {
        rateService.delete(id);
    }
}
