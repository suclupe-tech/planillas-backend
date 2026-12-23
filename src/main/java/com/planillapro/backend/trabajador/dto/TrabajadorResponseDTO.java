package com.planillapro.backend.trabajador.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
public class TrabajadorResponseDTO {

    private Long id;

    private Long empresaId;
    private String empresaRazonSocial;

    private String tipoDocumento;
    private String numeroDocumento;

    private String nombres;
    private String apellidos;

    private LocalDate fechaNacimiento;
    private String codigoMarcacion;
    private String telefono;
    private String email;
    private String direccion;

    private LocalDate fechaIngreso;
    private LocalDate fechaCese;

    private String cargo;
    private String area;

    private String tipoContrato;
    private String regimenLaboral;

    private BigDecimal sueldoBase;

    private String sistemaPension;
    private String afp;
    private String tipoComisionAfp;
    private String cuspp;
    private Boolean tieneAsignacionFamiliar;
    private String sexo;
    private String categoriaOcupacional;
    private String excepcionDescanso;
    private String exclusionJornada;
    private String ocupacionCodigo;
    private String ocupacionNombre;
    private String situacionEducativa;
    private String modalidadContrato;
    private Boolean discapacidad;

    private String estado;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}