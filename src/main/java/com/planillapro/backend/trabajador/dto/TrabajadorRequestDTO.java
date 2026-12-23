package com.planillapro.backend.trabajador.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class TrabajadorRequestDTO {

    @NotNull(message = "La empresa es obligatoria")
    private Long empresaId;

    @NotBlank(message = "El tipo de documento es obligatorio")
    @Size(max = 20, message = "El tipo de documento no debe superar 20 caracteres")
    private String tipoDocumento;

    @NotBlank(message = "El número de documento es obligatorio")
    @Size(max = 20, message = "El número de documento no debe superar 20 caracteres")
    private String numeroDocumento;

    @NotBlank(message = "Los nombres son obligatorios")
    @Size(max = 100, message = "Los nombres no deben superar 100 caracteres")
    private String nombres;

    @NotBlank(message = "Los apellidos son obligatorios")
    @Size(max = 100, message = "Los apellidos no deben superar 100 caracteres")
    private String apellidos;

    @NotNull(message = "La fecha de nacimiento es obligatoria")
    @Past(message = "La fecha de nacimiento debe ser anterior a hoy")
    private LocalDate fechaNacimiento;

    @Size(max = 20, message = "El código de marcación no debe superar 20 caracteres")
    @Pattern(regexp = "^[A-Za-z0-9]*$", message = "El código de marcación solo admite letras y números")
    private String codigoMarcacion;

    @Size(max = 20, message = "El teléfono no debe superar 20 caracteres")
    private String telefono;

    @Email(message = "El email no tiene un formato válido")
    @Size(max = 120, message = "El email no debe superar 120 caracteres")
    private String email;

    @Size(max = 250, message = "La dirección no debe superar 250 caracteres")
    private String direccion;

    @NotNull(message = "La fecha de ingreso es obligatoria")
    private LocalDate fechaIngreso;

    private LocalDate fechaCese;

    @Size(max = 100, message = "El cargo no debe superar 100 caracteres")
    private String cargo;

    @Size(max = 100, message = "El área no debe superar 100 caracteres")
    private String area;

    @Size(max = 50, message = "El tipo de contrato no debe superar 50 caracteres")
    private String tipoContrato;

    @Size(max = 50, message = "El régimen laboral no debe superar 50 caracteres")
    private String regimenLaboral;

    @NotNull(message = "El sueldo base es obligatorio")
    @DecimalMin(value = "0.00", message = "El sueldo base no puede ser negativo")
    private BigDecimal sueldoBase;

    // Opcionales para no romper el frontend actual: si no se envían,
    // al crear se usa ONP sin asignación familiar y al actualizar se conserva lo guardado.
    @Pattern(regexp = "AFP|ONP", message = "El sistema de pensión debe ser AFP u ONP")
    private String sistemaPension;

    @Pattern(
            regexp = "HABITAT|INTEGRA|PRIMA|PROFUTURO",
            message = "La AFP debe ser HABITAT, INTEGRA, PRIMA o PROFUTURO"
    )
    private String afp;

    @Pattern(regexp = "FLUJO|MIXTA", message = "El tipo de comisión AFP debe ser FLUJO o MIXTA")
    private String tipoComisionAfp;

    @Size(max = 12, message = "El CUSPP no debe superar 12 caracteres")
    private String cuspp;

    private Boolean tieneAsignacionFamiliar;

    // Datos para el T-Registro (opcionales: sin ellos el trabajador no se exporta).
    @Pattern(regexp = "^$|M|F", message = "El sexo debe ser M o F")
    private String sexo;

    @Pattern(regexp = "^$|EJECUTIVO|EMPLEADO|OBRERO", message = "La categoría debe ser EJECUTIVO, EMPLEADO u OBRERO")
    private String categoriaOcupacional;

    @Pattern(regexp = "^$|FAMILIAR|DIRECCION|SIN_FISCALIZACION|PARTICIPACION_TARIFA",
            message = "La excepción de descanso debe ser FAMILIAR, DIRECCION, SIN_FISCALIZACION o PARTICIPACION_TARIFA")
    private String excepcionDescanso;

    @Pattern(regexp = "^$|DIRECCION|CONFIANZA|SIN_FISCALIZACION|INTERMITENTE",
            message = "La exclusión de jornada debe ser DIRECCION, CONFIANZA, SIN_FISCALIZACION o INTERMITENTE")
    private String exclusionJornada;

    @Pattern(regexp = "^$|\\d{6}", message = "El código de ocupación tiene 6 dígitos")
    private String ocupacionCodigo;

    @Pattern(regexp = "^$|0[1-9]|1\\d|2[01]", message = "Situación educativa no válida")
    private String situacionEducativa;

    @Pattern(regexp = "^$|[3-9]|1[0-3]", message = "Modalidad de contrato no válida")
    private String modalidadContrato;

    private Boolean discapacidad;
}