package com.planillapro.backend.planilla.dto;

import java.util.List;

public record PaginaAuditoriaDTO(
        List<AuditoriaPlanillaResponseDTO> contenido,
        int pagina,
        int tamano,
        long totalElementos,
        boolean hayMas
) {
}
