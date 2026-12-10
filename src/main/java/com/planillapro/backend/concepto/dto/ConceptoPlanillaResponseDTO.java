package com.planillapro.backend.concepto.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class ConceptoPlanillaResponseDTO {

    private Long id;

    private String codigo;
    private String nombre;
    private String descripcion;

    private String tipo;
    private String formula;

    private Boolean esRemunerativo;
    private Boolean afectaAfpOnp;
    private Boolean afectaEssalud;

    private Boolean esVariable;
    private Boolean afectaQuinta;
    private String codigoPlame;

    /** null = concepto del sistema. */
    private Long empresaId;

    /** Los conceptos del sistema no se editan. */
    private Boolean editable;

    /** false = lo calcula la planilla automáticamente (no se registra a mano). */
    private Boolean manual;

    private String estado;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}