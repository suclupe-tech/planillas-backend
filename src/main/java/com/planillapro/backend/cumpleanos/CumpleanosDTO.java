package com.planillapro.backend.cumpleanos;

import java.time.LocalDate;

/** Un cumpleaños próximo: diasFaltantes = 0 significa hoy. */
public record CumpleanosDTO(
        Long trabajadorId,
        String nombres,
        String apellidos,
        String area,
        String cargo,
        LocalDate fecha,
        int diasFaltantes,
        int edad) {
}
