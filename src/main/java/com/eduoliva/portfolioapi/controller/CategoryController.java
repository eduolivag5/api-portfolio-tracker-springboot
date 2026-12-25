package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.CategoryRequest;
import com.eduoliva.portfolioapi.dto.CategoryResponse;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.service.CategoryService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_CATEGORIES)
public class CategoryController {

    private final CategoryService categoryService;

    @Operation(summary = "Listar categorias")
    @GetMapping
    public List<CategoryResponse> findAll(
            @Parameter(description = "Filtra por tipo: `INCOME` (ingresos) o `EXPENSE` (gastos)")
            @RequestParam(required = false) TransactionType type) {
        return categoryService.findAll(type);
    }

    @Operation(summary = "Obtener una categoria")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public CategoryResponse findById(@Parameter(description = "Id de la categoria") @PathVariable Long id) {
        return categoryService.findById(id);
    }

    @Operation(summary = "Crear una categoria", description = "No puede haber dos categorias con el mismo nombre y tipo.")
    @ApiResponse(responseCode = "201", description = "Categoria creada")
    @ApiErrors.BadRequest
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse create(@Valid @RequestBody CategoryRequest request) {
        return categoryService.create(request);
    }

    @Operation(summary = "Actualizar una categoria", description = "Sustituye todos los datos de la categoria.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public CategoryResponse update(@Parameter(description = "Id de la categoria") @PathVariable Long id,
                                   @Valid @RequestBody CategoryRequest request) {
        return categoryService.update(id, request);
    }

    @Operation(summary = "Eliminar una categoria",
            description = "Borra la categoria y sus presupuestos. Sus movimientos no se borran: quedan sin categoria.")
    @ApiResponse(responseCode = "204", description = "Categoria eliminada")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id de la categoria") @PathVariable Long id) {
        categoryService.delete(id);
    }
}
