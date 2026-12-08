package com.planillapro.backend.liquidacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.trabajador.Trabajador;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Datos que se ingresan al liquidar a un trabajador. Los montos viven en detalle_planilla. */
@Getter
@Setter
@Entity
@Table(name = "liquidacion_cese")
public class LiquidacionCese {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "periodo_planilla_id", nullable = false, unique = true)
    private PeriodoPlanilla periodoPlanilla;

    @ManyToOne
    @JoinColumn(name = "trabajador_id", nullable = false)
    private Trabajador trabajador;

    @Column(name = "fecha_cese", nullable = false)
    private LocalDate fechaCese;

    @Column(name = "motivo_cese", nullable = false, length = 40)
    private String motivoCese;

    @Column(name = "dias_vacaciones_pendientes", nullable = false)
    private BigDecimal diasVacacionesPendientes = BigDecimal.ZERO;

    /** Solo para despido arbitrario con contrato a plazo fijo. */
    @Column(name = "fecha_fin_contrato")
    private LocalDate fechaFinContrato;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}
