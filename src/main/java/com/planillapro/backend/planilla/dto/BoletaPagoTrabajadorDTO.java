package com.planillapro.backend.planilla.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;
import java.time.LocalDate;

@Getter
@Setter
public class BoletaPagoTrabajadorDTO {
    
    private Long empresaId;
    private String empresaRazonSocial;
    private String empresaRuc;
    private String empresaDireccion;
    private String empresaRegimenLaboral;
    private String representanteLegal;
    private String representanteTipoDocumento;
    private String representanteNumeroDocumento;

    private Long periodoPlanillaId;
    private String periodoNombre;
    private String periodoTipo;
    private String periodoEstado;
    private LocalDate fechaEmision;

    private Long trabajadorId;
    private String trabajadorNombres;
    private String trabajadorApellidos;
    private String trabajadorTipoDocumento;
    private String trabajadorDocumento;
    private LocalDate trabajadorFechaIngreso;
    private LocalDate trabajadorFechaCese;
    private String motivoCese;
    private BigDecimal sueldoBase;
    private String sistemaPension;
    private String afp;
    private String tipoComisionAfp;
    private String cuspp;
    private LocalDate periodoFechaInicio;
    private LocalDate periodoFechaFin;
    /** Días del periodo en que el trabajador estuvo contratado (30 si fue todo el mes). Null en gratificación. */
    private Integer diasLaborados;
    /** Suma de horas extra registradas en Asistencia durante el periodo. */
    private BigDecimal horasExtra;
    private String cargo;
    private String area;

    private List<BoletaPagoDetalleDTO> ingresos;
    private List<BoletaPagoDetalleDTO> descuentos;

    private BigDecimal totalIngresos;
    private BigDecimal totalDescuentos;
    private BigDecimal netoPagar;
    /** Aportes que paga el empleador (EsSalud). No se descuentan al trabajador. */
    private List<BoletaPagoDetalleDTO> aportesEmpleador;
    private BigDecimal totalAportesEmpleador;
}