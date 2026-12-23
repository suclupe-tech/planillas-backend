package com.planillapro.backend.trabajador.dto;

import java.time.LocalDate;

/** Una planilla cerrada en la que se le pagó al trabajador. */
public record PlanillaCerradaDTO(Long periodoId, String nombre, String tipo, LocalDate fechaFin) {
}
