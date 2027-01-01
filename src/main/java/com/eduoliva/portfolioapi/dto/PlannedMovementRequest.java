package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.PlanFrequency;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.YearMonth;

@Schema(description = "Ingreso o gasto planificado")
public record PlannedMovementRequest(
        @Schema(description = "`INCOME` (ingreso) o `EXPENSE` (gasto, por defecto)", example = "EXPENSE") TransactionType type,
        @Schema(description = "Que es", example = "Ordenador nuevo") @NotBlank @Size(max = 150) String name,
        @Schema(description = "Importe aproximado (en los mensuales, el de cada mes)", example = "1000") @NotNull @Positive BigDecimal amount,
        @Schema(description = "Tu parte en porcentaje si es compartido (p. ej. 50). Vacio o 100 = todo tuyo", example = "50")
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal sharePercent,
        @Schema(description = "Moneda (por defecto, la base)", example = "EUR") @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @Schema(description = "`ONCE` (una vez) o `MONTHLY` (cada mes)", example = "ONCE") @NotNull PlanFrequency frequency,
        @Schema(description = "Mes del gasto (en los mensuales, el primero)", example = "2027-03", type = "string") @NotNull YearMonth startMonth,
        @Schema(description = "Ultimo mes (solo mensuales; vacio = sin fin)", example = "2027-12", type = "string") YearMonth endMonth,
        @Schema(description = "Categoria (opcional)") Long categoryId,
        @Schema(description = "Ya hecho o cobrado (solo puntuales): deja de contar en la prevision") Boolean done,
        @Schema(description = "Notas") @Size(max = 500) String notes) {
}
