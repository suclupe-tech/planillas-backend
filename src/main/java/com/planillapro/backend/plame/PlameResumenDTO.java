package com.planillapro.backend.plame;

import java.util.List;

/** Qué se va a exportar a PLAME para un mes, antes de descargar. */
public record PlameResumenDTO(
        String periodo,
        String archivoZip,
        List<String> archivos,
        List<String> planillasIncluidas,
        int trabajadores,
        int lineasRem,
        int lineasJor,
        List<String> advertencias
) {
}
