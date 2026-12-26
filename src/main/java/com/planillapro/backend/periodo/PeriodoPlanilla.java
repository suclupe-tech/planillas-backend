package com.planillapro.backend.periodo;

import com.planillapro.backend.empresa.Empresa;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "periodo_planilla")
public class PeriodoPlanilla {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    /** Solo en liquidaciones: el periodo es de un único trabajador. */
    @ManyToOne
    @JoinColumn(name = "trabajador_id")
    private com.planillapro.backend.trabajador.Trabajador trabajador;

    @Column(name = "nombre", nullable = false, length = 120)
    private String nombre;

    @Column(name = "tipo", nullable = false, length = 30)
    private String tipo;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio;

    @Column(name = "fecha_fin", nullable = false)
    private LocalDate fechaFin;

    @Column(name = "estado", nullable = false, length = 20)
    private String estado = "ABIERTO";

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Solo lectura: las escribe PlanillasDesactualizadas con SQL (ver V41). */
    @Column(name = "desactualizada_desde", insertable = false, updatable = false)
    private LocalDateTime desactualizadaDesde;

    @Column(name = "cambios_pendientes", insertable = false, updatable = false)
    private Integer cambiosPendientes;

    @Column(name = "ultimo_cambio", insertable = false, updatable = false)
    private String ultimoCambio;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();

        if (this.estado == null || this.estado.isBlank()) {
            this.estado = "ABIERTO";
        }
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}