package com.planillapro.backend.asistencia.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public class AsistenciaResponseDTO {

    private Long id;

    private Long empresaId;
    private Long trabajadorId;

    private String trabajadorNombre;

    private LocalDate fecha;

    private LocalTime horaEntrada;
    private LocalTime horaSalida;

    private BigDecimal horasTrabajadas;
    private BigDecimal horasExtra;
    private BigDecimal horasDescanso;

    private String estado;
    private String observacion;

    private LocalDate fechaDescansoSustitutorio;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getEmpresaId() {
        return empresaId;
    }

    public void setEmpresaId(Long empresaId) {
        this.empresaId = empresaId;
    }

    public Long getTrabajadorId() {
        return trabajadorId;
    }

    public void setTrabajadorId(Long trabajadorId) {
        this.trabajadorId = trabajadorId;
    }

    public String getTrabajadorNombre() {
        return trabajadorNombre;
    }

    public void setTrabajadorNombre(String trabajadorNombre) {
        this.trabajadorNombre = trabajadorNombre;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public LocalTime getHoraEntrada() {
        return horaEntrada;
    }

    public void setHoraEntrada(LocalTime horaEntrada) {
        this.horaEntrada = horaEntrada;
    }

    public LocalTime getHoraSalida() {
        return horaSalida;
    }

    public void setHoraSalida(LocalTime horaSalida) {
        this.horaSalida = horaSalida;
    }

    public BigDecimal getHorasTrabajadas() {
        return horasTrabajadas;
    }

    public void setHorasTrabajadas(BigDecimal horasTrabajadas) {
        this.horasTrabajadas = horasTrabajadas;
    }

    public BigDecimal getHorasExtra() {
        return horasExtra;
    }

    public void setHorasExtra(BigDecimal horasExtra) {
        this.horasExtra = horasExtra;
    }

    public BigDecimal getHorasDescanso() {
        return horasDescanso;
    }

    public void setHorasDescanso(BigDecimal horasDescanso) {
        this.horasDescanso = horasDescanso;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public String getObservacion() {
        return observacion;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }

    /** No comprendido en la jornada máxima: sus horas extra no se pagan como sobretiempo. */
    private boolean fueraJornadaMaxima;

    public boolean isFueraJornadaMaxima() {
        return fueraJornadaMaxima;
    }

    public void setFueraJornadaMaxima(boolean fueraJornadaMaxima) {
        this.fueraJornadaMaxima = fueraJornadaMaxima;
    }

    /** Trabajador exceptuado (D.S. 012-92-TR, art. 5): esas horas en descanso semanal no llevan recargo. */
    private boolean descansoExceptuado;

    public boolean isDescansoExceptuado() {
        return descansoExceptuado;
    }

    public void setDescansoExceptuado(boolean descansoExceptuado) {
        this.descansoExceptuado = descansoExceptuado;
    }

    public LocalDate getFechaDescansoSustitutorio() {
        return fechaDescansoSustitutorio;
    }

    public void setFechaDescansoSustitutorio(LocalDate fechaDescansoSustitutorio) {
        this.fechaDescansoSustitutorio = fechaDescansoSustitutorio;
    }
}
