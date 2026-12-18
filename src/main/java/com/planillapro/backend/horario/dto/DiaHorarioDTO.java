package com.planillapro.backend.horario.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Un día del horario. horasJornada = 0 significa día de descanso. */
public record DiaHorarioDTO(
        @NotNull @Min(1) @Max(7) Integer diaSemana,
        @NotNull(message = "Indique las horas de jornada")
        @DecimalMin(value = "0", message = "Las horas de jornada no pueden ser negativas")
        @DecimalMax(value = "24", message = "Las horas de jornada no pueden superar 24")
        BigDecimal horasJornada,
        @NotNull(message = "Indique los minutos de refrigerio")
        @Min(value = 0, message = "El refrigerio no puede ser negativo")
        @Max(value = 240, message = "El refrigerio no puede superar 240 minutos")
        Integer minutosRefrigerio
) {
}
