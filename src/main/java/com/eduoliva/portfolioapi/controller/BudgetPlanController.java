package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.BudgetOverviewResponse;
import com.eduoliva.portfolioapi.dto.BudgetRuleRequest;
import com.eduoliva.portfolioapi.dto.BudgetRuleResponse;
import com.eduoliva.portfolioapi.service.BudgetPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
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
import java.util.List;

@RestController
@RequestMapping("/api/budget-plan")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_BUDGETS)
public class BudgetPlanController {

    private final BudgetPlanService planService;

    @Schema(description = "Nueva cantidad de un objetivo")
    public record AmountRequest(@Schema(example = "600.00") @NotNull @Positive BigDecimal amount) {
    }

    @Operation(summary = "Resumen del presupuesto",
            description = "Cada mes (del mas antiguo al actual): ingresos, gastos, ahorro y si cumplio sus objetivos. Del actual, ademas, los recurrentes pendientes y cuanto se puede gastar.")
    @GetMapping("/overview")
    public BudgetOverviewResponse overview(
            @Parameter(description = "Meses hacia atras, contando el actual (1-36)", example = "12")
            @RequestParam(defaultValue = "12") int months) {
        return planService.overview(months);
    }

    @Operation(summary = "Objetivos vigentes")
    @GetMapping("/rules")
    public List<BudgetRuleResponse> rules() {
        return planService.activeRules();
    }

    @Operation(summary = "Crear un objetivo", description = "Uno de ahorro como mucho, y un limite por categoria.")
    @ApiResponse(responseCode = "201", description = "Objetivo creado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping("/rules")
    @ResponseStatus(HttpStatus.CREATED)
    public BudgetRuleResponse create(@Valid @RequestBody BudgetRuleRequest request) {
        return planService.create(request);
    }

    @Operation(summary = "Cambiar la cantidad de un objetivo", description = "Desde este mes; los anteriores se quedan con la cantidad que tenian.")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/rules/{id}")
    public BudgetRuleResponse update(@Parameter(description = "Id del objetivo") @PathVariable Long id,
                                     @Valid @RequestBody AmountRequest request) {
        return planService.updateAmount(id, request.amount());
    }

    @Operation(summary = "Quitar un objetivo", description = "Deja de aplicar desde este mes; los meses pasados lo conservan.")
    @ApiResponse(responseCode = "204", description = "Objetivo quitado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @DeleteMapping("/rules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del objetivo") @PathVariable Long id) {
        planService.delete(id);
    }
}
