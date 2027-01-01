package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.AccountEvolutionResponse;
import com.eduoliva.portfolioapi.dto.AccountRequest;
import com.eduoliva.portfolioapi.dto.AccountResponse;
import com.eduoliva.portfolioapi.dto.AmortizationResponse;
import com.eduoliva.portfolioapi.dto.BalanceSnapshotResponse;
import com.eduoliva.portfolioapi.dto.BalanceUpdateRequest;
import com.eduoliva.portfolioapi.dto.InterestEstimateResponse;
import com.eduoliva.portfolioapi.service.AccountService;
import com.eduoliva.portfolioapi.service.NetWorthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_ACCOUNTS)
public class AccountController {

    private final AccountService accountService;
    private final NetWorthService netWorthService;

    @Operation(summary = "Listar cuentas", description = "Devuelve las cuentas ordenadas por nombre.")
    @GetMapping
    public List<AccountResponse> findAll(
            @Parameter(description = "Si es `true`, devuelve solo las cuentas activas")
            @RequestParam(defaultValue = "false") boolean onlyActive) {
        return accountService.findAll(onlyActive);
    }

    @Operation(summary = "Saldo total", description = "Suma de los saldos actuales de las cuentas **activas**, en la moneda base. Las deudas (prestamos, hipotecas y tarjetas de credito) restan.")
    @ApiResponse(responseCode = "200", description = "Saldo total",
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "{ \"totalBalance\": 15230.45 }")))
    @GetMapping("/total-balance")
    public Map<String, BigDecimal> totalBalance() {
        return Map.of("totalBalance", accountService.totalBalance());
    }

    @Operation(summary = "Obtener una cuenta")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public AccountResponse findById(@Parameter(description = "Id de la cuenta") @PathVariable Long id) {
        return accountService.findById(id);
    }

    @Operation(summary = "Evolucion del saldo de una cuenta",
            description = "Saldo a fin de cada mes (el ultimo punto es hoy) con los intereses cobrados, y prevision hasta fin del mes dentro de `forecastMonths` meses con lo que entra habitualmente y los intereses que generara.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}/evolution")
    public AccountEvolutionResponse evolution(@Parameter(description = "Id de la cuenta") @PathVariable Long id,
                                              @Parameter(description = "Meses de historico, incluido el actual") @RequestParam(defaultValue = "12") @Min(1) @Max(120) int months,
                                              @Parameter(description = "Meses de prevision despues del actual") @RequestParam(defaultValue = "12") @Min(0) @Max(360) int forecastMonths,
                                              @Parameter(description = "Intereses previstos netos: descontando la retencion del 19 %") @RequestParam(defaultValue = "false") boolean net) {
        return netWorthService.accountEvolution(id, months, forecastMonths, net);
    }

    @Operation(summary = "Intereses estimados",
            description = "Intereses brutos que genera una cuenta remunerada, un deposito o cualquier otra cuenta con `annualInterestRate`, con su saldo actual. Es una estimacion con interes simple.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @GetMapping("/{id}/interest-estimate")
    public InterestEstimateResponse interestEstimate(@Parameter(description = "Id de la cuenta") @PathVariable Long id) {
        return accountService.interestEstimate(id);
    }

    @Operation(summary = "Cuadro de amortizacion",
            description = "Cuotas pendientes de un prestamo o hipoteca a partir de su saldo actual. Usa `monthlyPayment` si esta indicada; si no, calcula la cuota para terminar en `maturityDate`. Supone que la proxima cuota es dentro de un mes.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @GetMapping("/{id}/amortization")
    public AmortizationResponse amortization(@Parameter(description = "Id de la cuenta") @PathVariable Long id) {
        return accountService.amortization(id);
    }

    @Operation(summary = "Crear una cuenta", description = "El nombre debe ser unico. Si no se indica, la moneda es `EUR` y la cuenta queda activa. Las cuentas remuneradas, depositos, prestamos e hipotecas necesitan `annualInterestRate`; los depositos, ademas, `maturityDate`; y los prestamos e hipotecas, `monthlyPayment` o `maturityDate`.")
    @ApiResponse(responseCode = "201", description = "Cuenta creada")
    @ApiErrors.BadRequest
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse create(@Valid @RequestBody AccountRequest request) {
        return accountService.create(request);
    }

    @Operation(summary = "Actualizar una cuenta", description = "Sustituye los datos de la cuenta. El nombre debe seguir siendo unico. Si se omiten `currency` o `active`, se conservan los valores actuales.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public AccountResponse update(@Parameter(description = "Id de la cuenta") @PathVariable Long id,
                                  @Valid @RequestBody AccountRequest request) {
        return accountService.update(id, request);
    }

    @Operation(summary = "Registrar un saldo",
            description = """
                    Guarda el saldo de la cuenta en una fecha (hoy si no se indica) dentro de su historico. \
                    Si ya habia un registro para esa fecha, se sobrescribe.

                    El saldo actual de la cuenta solo se actualiza si la fecha es la mas reciente del historico; \
                    si es una fecha pasada, solo se guarda en el historico.""")
    @ApiResponse(responseCode = "201", description = "Saldo registrado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping("/{id}/balance")
    @ResponseStatus(HttpStatus.CREATED)
    public BalanceSnapshotResponse updateBalance(@Parameter(description = "Id de la cuenta") @PathVariable Long id,
                                                 @Valid @RequestBody BalanceUpdateRequest request) {
        return accountService.updateBalance(id, request);
    }

    @Operation(summary = "Historico de saldos",
            description = "Registros de saldo de la cuenta ordenados por fecha ascendente. Sin filtros devuelve todo el historico.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}/history")
    public List<BalanceSnapshotResponse> history(
            @Parameter(description = "Id de la cuenta") @PathVariable Long id,
            @Parameter(description = "Fecha inicial, incluida (`yyyy-MM-dd`)", example = "2026-01-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Fecha final, incluida (`yyyy-MM-dd`). Por defecto, hoy si se indica `from`", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return accountService.history(id, from, to);
    }

    @Operation(summary = "Eliminar una cuenta",
            description = "Borra la cuenta y su historico de saldos. Sus movimientos no se borran: quedan sin cuenta asociada.")
    @ApiResponse(responseCode = "204", description = "Cuenta eliminada")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id de la cuenta") @PathVariable Long id) {
        accountService.delete(id);
    }
}
