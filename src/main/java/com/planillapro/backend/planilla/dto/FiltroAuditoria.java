package com.planillapro.backend.planilla.dto;

import java.time.LocalDate;

/** Filtros opcionales de la auditoría. Todos combinables; null o vacío = sin filtrar. */
public record FiltroAuditoria(
        String categoria,
        Long usuarioId,
        Long periodoId,
        String q,
        LocalDate desde,
        LocalDate hasta
) {
    public static FiltroAuditoria vacio() {
        return new FiltroAuditoria(null, null, null, null, null, null);
    }
}
