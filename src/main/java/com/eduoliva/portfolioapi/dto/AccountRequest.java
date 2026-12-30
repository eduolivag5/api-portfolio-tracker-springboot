package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.Frequency;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Datos para crear o actualizar una cuenta")
public record AccountRequest(
        @Schema(description = "Nombre unico de la cuenta", example = "Cuenta nomina")
        @NotBlank @Size(max = 100) String name,

        @Schema(description = """
                Tipo de cuenta: `CHECKING` (corriente), `SAVINGS` (ahorro), `REMUNERATED` (remunerada), \
                `DEPOSIT` (deposito a plazo), `HOUSING` (cuenta vivienda), `SHARED` (compartida), `INVESTMENT`, `BROKER`, `PENSION`, `CASH` (efectivo), \
                `LOAN` (prestamo), `MORTGAGE` (hipoteca), `CREDIT_CARD` (tarjeta de credito) u `OTHER`""",
                example = "CHECKING")
        @NotNull AccountType type,

        @Schema(description = "Entidad financiera", example = "ING")
        @Size(max = 100) String institution,

        @Schema(description = "Moneda (ISO 4217). Por defecto `EUR`", example = "EUR")
        @Pattern(regexp = "^[A-Z]{3}$", message = "debe ser un codigo ISO de 3 letras (ej. EUR)") String currency,

        @Schema(description = "Saldo actual. En deudas (`LOAN`, `MORTGAGE`, `CREDIT_CARD`), lo pendiente de pagar en positivo", example = "2500.00")
        @NotNull BigDecimal currentBalance,

        @Schema(description = "Si la cuenta esta activa. Por defecto `true`", example = "true")
        Boolean active,

        @Schema(description = "Interes nominal anual (TIN) en %. Obligatorio en `REMUNERATED`, `DEPOSIT`, `HOUSING`, `LOAN` y `MORTGAGE`", example = "2.50")
        @PositiveOrZero @DecimalMax("999") BigDecimal annualInterestRate,

        @Schema(description = "Cada cuanto se abonan los intereses. Si se omite, al vencimiento o desconocido", example = "MONTHLY")
        Frequency interestFrequency,

        @Schema(description = "Capital depositado o prestado al inicio", example = "10000.00")
        @Positive BigDecimal initialAmount,

        @Schema(description = "Fecha de apertura o de inicio", example = "2026-01-15")
        LocalDate openingDate,

        @Schema(description = "Vencimiento del deposito (obligatorio en `DEPOSIT`) o fecha de la ultima cuota del prestamo", example = "2027-01-15")
        LocalDate maturityDate,

        @Schema(description = "Cuota mensual. En `LOAN` y `MORTGAGE` hay que indicar esta o `maturityDate`", example = "250.00")
        @Positive BigDecimal monthlyPayment,

        @Schema(description = "Notas libres", example = "Cuenta principal")
        @Size(max = 500) String notes,

        @Schema(description = "Parte de la cuenta que es tuya, en %. Solo esa parte cuenta en el patrimonio y los totales. Por defecto 100. "
                + "0 = cuenta de otra persona: no suma nada, pero sirve como origen o destino de traspasos (p. ej. su aportacion a una cuenta conjunta)", example = "50")
        @DecimalMin("0") @DecimalMax("100") BigDecimal ownershipPercent,

        @Schema(description = "Nombre de su tarjeta en Cartera del iPhone, tal cual aparece alli: los pagos con Apple Pay con esa tarjeta "
                + "(registrados desde Atajos en POST /api/wallet/transactions) se apuntan en esta cuenta", example = "ING Débito")
        @Size(max = 100) String walletCardName
) {
    /** Sin tarjeta de Cartera. */
    public AccountRequest(String name, AccountType type, String institution, String currency, BigDecimal currentBalance,
                          Boolean active, BigDecimal annualInterestRate, Frequency interestFrequency, BigDecimal initialAmount,
                          LocalDate openingDate, LocalDate maturityDate, BigDecimal monthlyPayment, String notes,
                          BigDecimal ownershipPercent) {
        this(name, type, institution, currency, currentBalance, active, annualInterestRate, interestFrequency, initialAmount,
                openingDate, maturityDate, monthlyPayment, notes, ownershipPercent, null);
    }
}
