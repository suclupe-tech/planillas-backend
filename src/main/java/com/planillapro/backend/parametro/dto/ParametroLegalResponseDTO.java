package com.planillapro.backend.parametro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ParametroLegalResponseDTO {

    private Long id;
    private String codigo;
    private BigDecimal valor;
    private LocalDate vigenteDesde;
    private String fuente;
    private Boolean verificado;
    private String observacion;
    private LocalDateTime createdAt;
}
