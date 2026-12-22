package com.planillapro.backend.asistencia;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "asistencias")
public class Asistencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long empresaId;
    private Long trabajadorId;

    private LocalDate fecha;

    private LocalTime horaEntrada;
    private LocalTime horaSalida;

    private BigDecimal horasTrabajadas;
    private BigDecimal horasExtra;
    /** Horas en el día de descanso: se pagan aparte, con sobretasa del 100 %. */
    private BigDecimal horasDescanso;
    /** Día libre dado a cambio: si existe, el trabajo en descanso o feriado no lleva sobretasa. */
    private LocalDate fechaDescansoSustitutorio;

    private String estado;
    private String observacion;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();

        if (this.horasTrabajadas == null) {
            this.horasTrabajadas = BigDecimal.ZERO;
        }

        if (this.horasExtra == null) {
            this.horasExtra = BigDecimal.ZERO;
        }

        if (this.horasDescanso == null) {
            this.horasDescanso = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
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

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDate getFechaDescansoSustitutorio() {
        return fechaDescansoSustitutorio;
    }

    public void setFechaDescansoSustitutorio(LocalDate fechaDescansoSustitutorio) {
        this.fechaDescansoSustitutorio = fechaDescansoSustitutorio;
    }
}
