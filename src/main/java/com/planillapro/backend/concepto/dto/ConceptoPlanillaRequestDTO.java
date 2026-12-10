package com.planillapro.backend.concepto.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Concepto propio de una empresa. Si es remunerativo paga AFP/ONP y EsSalud;
 * los descuentos nunca son remunerativos ni variables.
 */
@Getter
@Setter
public class ConceptoPlanillaRequestDTO {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 120, message = "El nombre admite hasta 120 caracteres")
    private String nombre;

    @Size(max = 250, message = "La descripción admite hasta 250 caracteres")
    private String descripcion;

    @NotBlank(message = "El tipo es obligatorio")
    @Pattern(regexp = "INGRESO|DESCUENTO", message = "El tipo debe ser INGRESO o DESCUENTO")
    private String tipo;

    private Boolean esRemunerativo = false;

    private Boolean esVariable = false;

    /** Solo ingresos. null = sí (casi todo ingreso paga quinta). */
    private Boolean afectaQuinta;

    /** Código de la Tabla 22 de SUNAT; vacío = uno general según el tipo (0306 / 0706). */
    @Pattern(regexp = "^$|\\d{4}", message = "El código PLAME tiene 4 dígitos")
    private String codigoPlame;
}
