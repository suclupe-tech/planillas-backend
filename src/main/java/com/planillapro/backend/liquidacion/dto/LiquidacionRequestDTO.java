package com.planillapro.backend.liquidacion.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LiquidacionRequestDTO {

    @NotNull(message = "La fecha de cese es obligatoria")
    private LocalDate fechaCese;

    @NotBlank(message = "El motivo de cese es obligatorio")
    @Pattern(
            regexp = "RENUNCIA|TERMINO_CONTRATO|MUTUO_DISENSO|DESPIDO|DESPIDO_ARBITRARIO|JUBILACION|FALLECIMIENTO|OTRO",
            message = "Motivo de cese no válido"
    )
    private String motivoCese;

    /** Fin del contrato a plazo fijo. Obligatorio en despido arbitrario de un contrato a plazo fijo. */
    private LocalDate fechaFinContrato;

    /**
     * Días de vacaciones ya ganados (años completos) y no tomados.
     * Si no se envía, se toma el saldo del registro de vacaciones a la fecha de cese.
     */
    @DecimalMin(value = "0", message = "Los días de vacaciones pendientes no pueden ser negativos")
    @DecimalMax(value = "90", message = "Revisa los días de vacaciones pendientes (máximo 90)")
    private BigDecimal diasVacacionesPendientes;
}
