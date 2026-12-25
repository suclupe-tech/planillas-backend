package com.planillapro.backend.horario.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Horario semanal completo (7 días). En la respuesta, horasSemanales es la suma de jornadas,
 * personalizado indica si la empresa ya configuró su horario y advertencia avisa si se
 * supera la jornada máxima de 48 horas semanales.
 */
public record HorarioEmpresaDTO(
        @NotNull @Size(min = 7, max = 7, message = "El horario debe tener los 7 días de la semana")
        List<@Valid DiaHorarioDTO> dias,
        BigDecimal horasSemanales,
        Boolean personalizado,
        String advertencia,
        /** Al guardar: días libres a cambio que cayeron en un día que ahora es de descanso y se quitaron. */
        List<String> descansosQuitados
) {
    public HorarioEmpresaDTO(List<DiaHorarioDTO> dias, BigDecimal horasSemanales, Boolean personalizado, String advertencia) {
        this(dias, horasSemanales, personalizado, advertencia, List.of());
    }

    public HorarioEmpresaDTO conDescansosQuitados(List<String> quitados) {
        return new HorarioEmpresaDTO(dias, horasSemanales, personalizado, advertencia, quitados);
    }
}
