package com.planillapro.backend.vacacion.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AcumulacionRequestDTO(
        @NotNull(message = "Indica el año de servicio") @Min(value = 1, message = "El año de servicio empieza en 1")
        Integer anioServicio,
        @NotNull(message = "Indica la fecha del acuerdo escrito") LocalDate fechaAcuerdo,
        @Size(max = 250) String observacion
) {
}
