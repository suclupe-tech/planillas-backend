package com.planillapro.backend.plataforma.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Una empresa cliente vista desde el panel de la plataforma.
 * protegida: no se puede suspender desde el panel (por ejemplo, la empresa de la demo).
 * estadoSuscripcion: ver Suscripcion.Estado (SIN_CONTROL, AL_DIA, POR_VENCER, EN_GRACIA, SOLO_LECTURA).
 */
public record EmpresaClienteDTO(
        Long id,
        String ruc,
        String razonSocial,
        String nombreComercial,
        String regimenLaboral,
        String estado,
        LocalDateTime createdAt,
        long trabajadoresActivos,
        long usuarios,
        String administradorEmail,
        boolean protegida,
        LocalDate pagadoHasta,
        String estadoSuscripcion
) {
}
