package com.planillapro.backend.plataforma.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record EstadoEmpresaRequestDTO(
        @NotBlank(message = "El estado es obligatorio")
        @Pattern(regexp = "ACTIVA|SUSPENDIDA", message = "El estado debe ser ACTIVA o SUSPENDIDA")
        String estado
) {
}
