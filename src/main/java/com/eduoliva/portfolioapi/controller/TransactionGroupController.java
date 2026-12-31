package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.TransactionGroupAssignRequest;
import com.eduoliva.portfolioapi.dto.TransactionGroupRequest;
import com.eduoliva.portfolioapi.dto.TransactionGroupResponse;
import com.eduoliva.portfolioapi.service.TransactionGroupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/transaction-groups")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_GROUPS)
public class TransactionGroupController {

    private final TransactionGroupService groupService;

    @Operation(summary = "Listar grupos", description = "Con sus totales; los de movimientos mas recientes, primero.")
    @GetMapping
    public List<TransactionGroupResponse> findAll() {
        return groupService.findAll();
    }

    @Operation(summary = "Obtener un grupo", description = "Sus movimientos: `GET /api/transactions?groupId=`.")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public TransactionGroupResponse findById(@Parameter(description = "Id del grupo") @PathVariable Long id) {
        return groupService.findById(id);
    }

    @Operation(summary = "Crear un grupo", description = "No puede haber dos grupos con el mismo nombre.")
    @ApiResponse(responseCode = "201", description = "Grupo creado")
    @ApiErrors.BadRequest
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionGroupResponse create(@Valid @RequestBody TransactionGroupRequest request) {
        return groupService.create(request);
    }

    @Operation(summary = "Renombrar un grupo")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public TransactionGroupResponse rename(@Parameter(description = "Id del grupo") @PathVariable Long id,
                                           @Valid @RequestBody TransactionGroupRequest request) {
        return groupService.rename(id, request);
    }

    @Operation(summary = "Eliminar un grupo", description = "Sus movimientos no se borran: solo dejan de estar agrupados.")
    @ApiResponse(responseCode = "204", description = "Grupo eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del grupo") @PathVariable Long id) {
        groupService.delete(id);
    }

    @Operation(summary = "Meter movimientos en un grupo", description = "Si alguno estaba en otro grupo, pasa a este.")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping("/{id}/transactions")
    public TransactionGroupResponse addTransactions(@Parameter(description = "Id del grupo") @PathVariable Long id,
                                                    @Valid @RequestBody TransactionGroupAssignRequest request) {
        return groupService.addTransactions(id, request.transactionIds());
    }

    @Operation(summary = "Sacar movimientos de su grupo")
    @ApiResponse(responseCode = "204", description = "Movimientos sin grupo")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping("/ungroup")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeTransactions(@Valid @RequestBody TransactionGroupAssignRequest request) {
        groupService.removeTransactions(request.transactionIds());
    }
}
