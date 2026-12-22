package com.planillapro.backend.vacacion.dto;

import java.time.LocalDate;
import java.util.List;

import com.planillapro.backend.vacacion.SaldoVacaciones;

/** Saldo de vacaciones a una fecha y los periodos registrados. */
public record VacacionesTrabajadorDTO(
        Long trabajadorId,
        LocalDate fecha,
        SaldoVacaciones.Resultado saldo,
        List<VacacionResponseDTO> registros,
        List<AcumulacionResponseDTO> acumulaciones
) {
}
