package com.planillapro.backend.plataforma.dto;

import java.time.LocalDate;

/** Nuevo "pagado hasta" de la empresa. null quita el control de pago (la empresa nunca vence). */
public record PagoEmpresaRequestDTO(LocalDate pagadoHasta) {
}
