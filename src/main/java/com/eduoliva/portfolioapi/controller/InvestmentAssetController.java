package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.InvestmentAssetRequest;
import com.eduoliva.portfolioapi.dto.InvestmentAssetResponse;
import com.eduoliva.portfolioapi.dto.InvestmentHoldingResponse;
import com.eduoliva.portfolioapi.dto.InvestmentPriceUpdateRequest;
import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import com.eduoliva.portfolioapi.service.InvestmentAssetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@org.springframework.validation.annotation.Validated
@RequestMapping("/api/investments/assets")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_INVESTMENT_ASSETS)
public class InvestmentAssetController {

    private final InvestmentAssetService assetService;

    @Operation(summary = "Listar activos de inversion", description = "Devuelve los activos de inversion ordenados por ticker.")
    @GetMapping
    public List<InvestmentAssetResponse> findAll(
            @Parameter(description = "Filtrar por tipo de activo")
            @RequestParam(required = false) InvestmentAssetType type) {
        return assetService.findAll(type);
    }

    @Operation(summary = "Posiciones de todos los activos de inversion",
            description = """
                    Calcula la posicion actual de cada activo a partir de sus operaciones, con precio medio ponderado: \
                    titulos, coste, valor actual, ganancia/perdida no realizada y realizada, y dividendos netos.

                    Las comisiones e impuestos suman al coste de las compras y restan de ventas y dividendos.""")
    @GetMapping("/holdings")
    public List<InvestmentHoldingResponse> holdings(
            @Parameter(description = "Moneda de los importes (EUR o USD). Sin ella, cada activo en su moneda de cotizacion")
            @RequestParam(required = false) @jakarta.validation.constraints.Pattern(regexp = "EUR|USD") String currency) {
        return assetService.holdings(currency);
    }

    @Operation(summary = "Dar de alta un valor de Yahoo Finance",
            description = "Crea el activo con el nombre, tipo, moneda y precio que da Yahoo Finance (o devuelve el que ya existe con ese simbolo). Su precio se actualiza solo.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @PostMapping("/from-market")
    public InvestmentAssetResponse createFromMarket(@Valid @RequestBody com.eduoliva.portfolioapi.dto.MarketAssetRequest request) {
        return assetService.createFromMarket(request.symbol());
    }

    @Operation(summary = "Precio objetivo de venta",
            description = "Pone el precio por titulo al que se quiere vender (en EUR o USD). Con `price` vacio se quita.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}/target-price")
    public InvestmentAssetResponse updateTargetPrice(@Parameter(description = "Id del activo") @PathVariable Long id,
                                                     @Valid @RequestBody com.eduoliva.portfolioapi.dto.CryptoTargetPriceRequest request) {
        return assetService.updateTargetPrice(id, request.price(), request.currency());
    }

    @Operation(summary = "Obtener un activo")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public InvestmentAssetResponse findById(@Parameter(description = "Id del activo") @PathVariable Long id) {
        return assetService.findById(id);
    }

    @Operation(summary = "Posicion de un activo",
            description = "Igual que `/holdings`, pero solo para el activo indicado.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}/holding")
    public InvestmentHoldingResponse holding(@Parameter(description = "Id del activo") @PathVariable Long id) {
        return assetService.holding(id);
    }

    @Operation(summary = "Crear un activo",
            description = "El ticker se guarda en mayusculas y debe ser unico. Si no se indica moneda, se usa `EUR`.")
    @ApiResponse(responseCode = "201", description = "Activo creado")
    @ApiErrors.BadRequest
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InvestmentAssetResponse create(@Valid @RequestBody InvestmentAssetRequest request) {
        return assetService.create(request);
    }

    @Operation(summary = "Actualizar un activo", description = "Sustituye los datos del activo. Si se omiten `currentPrice` o `currency`, se conservan los valores actuales. La moneda no se puede cambiar si ya hay operaciones.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public InvestmentAssetResponse update(@Parameter(description = "Id del activo") @PathVariable Long id,
                                      @Valid @RequestBody InvestmentAssetRequest request) {
        return assetService.update(id, request);
    }

    @Operation(summary = "Actualizar el precio",
            description = "Cambia solo el precio actual del activo y registra la fecha de actualizacion (`priceUpdatedAt`).")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PatchMapping("/{id}/price")
    public InvestmentAssetResponse updatePrice(@Parameter(description = "Id del activo") @PathVariable Long id,
                                           @Valid @RequestBody InvestmentPriceUpdateRequest request) {
        return assetService.updatePrice(id, request.price());
    }

    @Operation(summary = "Eliminar un activo", description = "Borra el activo **y todas sus operaciones**.")
    @ApiResponse(responseCode = "204", description = "Activo eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del activo") @PathVariable Long id) {
        assetService.delete(id);
    }
}
