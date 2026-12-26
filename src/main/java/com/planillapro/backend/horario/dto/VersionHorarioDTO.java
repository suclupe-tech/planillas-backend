package com.planillapro.backend.horario.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Una versión del horario en el historial.
 *
 * @param vigenteDesde primer día en que rige; null = desde el inicio
 * @param vigenteHasta último día en que rige; null = sin fecha de fin
 * @param estado ANTERIOR, VIGENTE (rige hoy) o PROGRAMADO (empieza después de hoy)
 * @param porDefecto true si no la configuró la empresa (lunes a sábado 8 h, domingo descanso)
 */
public record VersionHorarioDTO(
        LocalDate vigenteDesde,
        LocalDate vigenteHasta,
        String estado,
        boolean porDefecto,
        BigDecimal horasSemanales,
        List<DiaHorarioDTO> dias
) {
}
