package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.SyncVersionResponse;
import com.eduoliva.portfolioapi.service.SyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sync")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_SYNC)
public class SyncController {

    private final SyncService syncService;

    @Operation(summary = "Version de los datos",
            description = """
                    Huella que cambia con cualquier alta, cambio o borrado de cuentas, movimientos, traspasos, categorias, \
                    recurrentes, presupuestos, inversiones, criptomonedas o tipos de cambio. La web la consulta cada poco \
                    y solo recarga los datos cuando cambia.""")
    @ApiResponse(responseCode = "200", description = "OK")
    @GetMapping
    public SyncVersionResponse version() {
        return syncService.version();
    }
}
