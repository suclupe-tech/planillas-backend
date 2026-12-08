package com.planillapro.backend.vacacion.dto;

import java.time.LocalDate;

public record VacacionResponseDTO(
        Long id,
        LocalDate fechaInicio,
        LocalDate fechaFin,
        Integer dias,
        String observacion
) {
}
