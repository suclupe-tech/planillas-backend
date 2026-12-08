package com.planillapro.backend.vacacion.dto;

import java.time.LocalDate;

/** Resumen por trabajador para mostrar avisos en la lista. */
public record AlertaVacacionesDTO(
        Long trabajadorId,
        int pendientes,
        int vencidos,
        LocalDate proximoVencimiento
) {
}
