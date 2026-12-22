package com.planillapro.backend.horario.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** nacional = true: viene del calendario oficial y no se puede borrar desde la empresa. */
public record FeriadoDTO(
        Long id,
        @NotNull(message = "Indica la fecha del feriado") LocalDate fecha,
        @NotBlank(message = "Indica el nombre del feriado")
        @Size(max = 120, message = "El nombre admite hasta 120 caracteres") String nombre,
        boolean nacional
) {
}
