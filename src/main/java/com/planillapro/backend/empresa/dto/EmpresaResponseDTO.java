package com.planillapro.backend.empresa.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class EmpresaResponseDTO {

    private Long id;
    private String ruc;
    private String razonSocial;
    private String nombreComercial;
    private String direccion;
    private String telefono;
    private String email;
    private String regimenLaboral;
    private String representanteLegal;
    private String representanteTipoDocumento;
    private String representanteNumeroDocumento;
    private String logo;
    private String estado;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}