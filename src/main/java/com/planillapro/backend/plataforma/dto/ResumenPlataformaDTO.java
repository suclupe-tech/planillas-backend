package com.planillapro.backend.plataforma.dto;

import java.util.List;

/** Empresas clientes y el tope de empresas del entorno (null si no hay tope). */
public record ResumenPlataformaDTO(List<EmpresaClienteDTO> empresas, Integer maxEmpresas) {
}
