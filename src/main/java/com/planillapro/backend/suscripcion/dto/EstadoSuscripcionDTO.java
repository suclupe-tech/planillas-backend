package com.planillapro.backend.suscripcion.dto;

import java.time.LocalDate;

/**
 * diasRestantes: días hasta el vencimiento (negativo si ya venció).
 * mensaje: aviso para mostrar al usuario, o null si no hay nada que avisar.
 */
public record EstadoSuscripcionDTO(
        String estado,
        LocalDate pagadoHasta,
        Long diasRestantes,
        LocalDate soloLecturaDesde,
        String mensaje
) {
}
