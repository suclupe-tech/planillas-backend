package com.planillapro.backend.parametro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ParametroLegalRequestDTO {

    @NotBlank(message = "El código es obligatorio")
    @Pattern(regexp = "[A-Z0-9_]{1,60}", message = "El código solo admite mayúsculas, números y guion bajo")
    private String codigo;

    @NotNull(message = "El valor es obligatorio")
    @DecimalMin(value = "0.00", message = "El valor no puede ser negativo")
    private BigDecimal valor;

    @NotNull(message = "La fecha de vigencia es obligatoria")
    private LocalDate vigenteDesde;

    @Size(max = 250, message = "La fuente no debe superar 250 caracteres")
    private String fuente;

    private Boolean verificado;

    @Size(max = 250, message = "La observación no debe superar 250 caracteres")
    private String observacion;
}
