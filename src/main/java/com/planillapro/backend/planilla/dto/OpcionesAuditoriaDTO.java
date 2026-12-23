package com.planillapro.backend.planilla.dto;

import java.util.List;
import java.util.Map;

/** Lo que necesita la pantalla para armar sus filtros, sin descargar toda la auditoría. */
public record OpcionesAuditoriaDTO(
        long total,
        Map<String, Long> porCategoria,
        List<Opcion> usuarios,
        List<Opcion> periodos
) {
    public record Opcion(Long id, String nombre) {
    }
}
