package com.planillapro.backend.plataforma.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Alta de una empresa cliente junto con su primer administrador. */
public record AltaEmpresaRequestDTO(
        @NotBlank(message = "El RUC es obligatorio")
        @Pattern(regexp = "(10|15|17|20)\\d{9}", message = "El RUC debe tener 11 dígitos y empezar con 10, 15, 17 o 20")
        String ruc,

        @NotBlank(message = "La razón social es obligatoria")
        @Size(max = 150, message = "La razón social no debe superar 150 caracteres")
        String razonSocial,

        @Size(max = 150, message = "El nombre comercial no debe superar 150 caracteres")
        String nombreComercial,

        @NotBlank(message = "El régimen laboral es obligatorio")
        @Pattern(regexp = "GENERAL|PEQUENA_EMPRESA|MICRO_EMPRESA", message = "Régimen laboral no válido")
        String regimenLaboral,

        @NotBlank(message = "Los nombres del administrador son obligatorios")
        @Size(max = 100, message = "Los nombres no deben superar 100 caracteres")
        String adminNombres,

        @NotBlank(message = "Los apellidos del administrador son obligatorios")
        @Size(max = 100, message = "Los apellidos no deben superar 100 caracteres")
        String adminApellidos,

        @NotBlank(message = "El email del administrador es obligatorio")
        @Email(message = "El email del administrador no tiene un formato válido")
        @Size(max = 120, message = "El email no debe superar 120 caracteres")
        String adminEmail,

        @NotBlank(message = "La contraseña inicial es obligatoria")
        @Size(min = 10, max = 72, message = "La contraseña inicial debe tener entre 10 y 72 caracteres")
        String adminPassword
) {
}
