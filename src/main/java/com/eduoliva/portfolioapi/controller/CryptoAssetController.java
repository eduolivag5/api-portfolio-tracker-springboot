package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.CryptoAssetRequest;
import com.eduoliva.portfolioapi.dto.CryptoAssetResponse;
import com.eduoliva.portfolioapi.dto.CryptoHoldingResponse;
import com.eduoliva.portfolioapi.dto.CryptoPriceUpdateRequest;
import com.eduoliva.portfolioapi.dto.CryptoFavoriteRequest;
import com.eduoliva.portfolioapi.dto.CryptoTargetPriceRequest;
import com.eduoliva.portfolioapi.service.CryptoAssetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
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
@RequestMapping("/api/crypto/assets")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_CRYPTO_ASSETS)
public class CryptoAssetController {

    private static final String CURRENCY = "^[A-Z]{3}$";

    private final CryptoAssetService assetService;

    @Operation(summary = "Listar criptoactivos", description = "Devuelve los criptoactivos ordenados por simbolo.")
    @GetMapping
    public List<CryptoAssetResponse> findAll() {
        return assetService.findAll();
    }

    @Operation(summary = "Posiciones de todos los criptoactivos",
            description = """
                    Calcula la posicion actual de cada criptoactivo a partir de sus operaciones: cantidad en cartera, \
                    total invertido, ingresos por ventas, precio medio de compra, valor actual y ganancia/perdida no realizada.

                    Las comisiones en fiat suman al coste de las compras y restan a los ingresos de las ventas; \
                    las comisiones pagadas en la propia cripto reducen la cantidad.

                    Con `currency`, los importes (invertido, ventas, valor y ganancia) se dan en esa moneda: cada \
                    operacion al cambio de su dia y el valor al de hoy. Los precios siguen en `priceCurrency` (USD).""")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping("/holdings")
    public List<CryptoHoldingResponse> holdings(
            @Parameter(description = "Moneda de los importes (ISO 4217). Por defecto, la del precio de cada cripto", example = "EUR")
            @RequestParam(required = false) @Pattern(regexp = CURRENCY) String currency) {
        return assetService.holdings(currency);
    }

    @Operation(summary = "Obtener un criptoactivo")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public CryptoAssetResponse findById(@Parameter(description = "Id del criptoactivo") @PathVariable Long id) {
        return assetService.findById(id);
    }

    @Operation(summary = "Posicion de un criptoactivo",
            description = "Igual que `/holdings`, pero solo para el criptoactivo indicado.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}/holding")
    public CryptoHoldingResponse holding(@Parameter(description = "Id del criptoactivo") @PathVariable Long id,
            @Parameter(description = "Moneda de los importes (ISO 4217)", example = "EUR")
            @RequestParam(required = false) @Pattern(regexp = CURRENCY) String currency) {
        return assetService.holding(id, currency);
    }

    @Operation(summary = "Crear un criptoactivo",
            description = "El simbolo se guarda en mayusculas y debe ser unico. Si no se indica moneda del precio, se usa `USD`.")
    @ApiResponse(responseCode = "201", description = "Criptoactivo creado")
    @ApiErrors.BadRequest
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CryptoAssetResponse create(@Valid @RequestBody CryptoAssetRequest request) {
        return assetService.create(request);
    }

    @Operation(summary = "Actualizar un criptoactivo", description = "Sustituye los datos del criptoactivo. Si se omiten `currentPrice` o `priceCurrency`, se conservan los valores actuales.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public CryptoAssetResponse update(@Parameter(description = "Id del criptoactivo") @PathVariable Long id,
                                      @Valid @RequestBody CryptoAssetRequest request) {
        return assetService.update(id, request);
    }

    @Operation(summary = "Actualizar el precio",
            description = "Cambia solo el precio actual del criptoactivo y registra la fecha de actualizacion (`priceUpdatedAt`).")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PatchMapping("/{id}/price")
    public CryptoAssetResponse updatePrice(@Parameter(description = "Id del criptoactivo") @PathVariable Long id,
                                           @Valid @RequestBody CryptoPriceUpdateRequest request) {
        return assetService.updatePrice(id, request.price());
    }

    @Operation(summary = "Precio objetivo de venta",
            description = "Pone el precio por unidad al que se quiere vender (en EUR o USD). Con `price` vacio se quita.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}/target-price")
    public CryptoAssetResponse updateTargetPrice(@Parameter(description = "Id del criptoactivo") @PathVariable Long id,
                                                 @Valid @RequestBody CryptoTargetPriceRequest request) {
        return assetService.updateTargetPrice(id, request.price(), request.currency());
    }

    @Operation(summary = "Favorito",
            description = "Marca o quita la moneda de favoritos. Los avisos del inicio sobre caidas solo salen de las favoritas.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}/favorite")
    public CryptoAssetResponse updateFavorite(@Parameter(description = "Id del criptoactivo") @PathVariable Long id,
                                              @Valid @RequestBody CryptoFavoriteRequest request) {
        return assetService.updateFavorite(id, request.favorite());
    }

    @Operation(summary = "Eliminar un criptoactivo", description = "Borra el criptoactivo **y todas sus operaciones**.")
    @ApiResponse(responseCode = "204", description = "Criptoactivo eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del criptoactivo") @PathVariable Long id) {
        assetService.delete(id);
    }
}
