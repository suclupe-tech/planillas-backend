package com.planillapro.backend.vacacion;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Acuerdo escrito para acumular el descanso de un año de servicio con el del siguiente (DL 713, art. 18).
 * Mientras surta efecto, ese año no vence ni genera indemnización vacacional en su plazo normal.
 */
@Getter
@Setter
@Entity
@Table(name = "acumulacion_vacaciones")
public class AcumulacionVacaciones {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "trabajador_id", nullable = false)
    private Long trabajadorId;

    @Column(name = "anio_servicio", nullable = false)
    private Integer anioServicio;

    @Column(name = "fecha_acuerdo", nullable = false)
    private LocalDate fechaAcuerdo;

    @Column(name = "observacion", length = 250)
    private String observacion;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}
