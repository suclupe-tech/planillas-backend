package com.planillapro.backend.empresa;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "empresa")
public class Empresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ruc", nullable = false, unique = true, length = 11)
    private String ruc;

    @Column(name = "razon_social", nullable = false, length = 150)
    private String razonSocial;

    @Column(name = "nombre_comercial", length = 150)
    private String nombreComercial;

    @Column(name = "direccion", length = 250)
    private String direccion;

    @Column(name = "telefono", length = 20)
    private String telefono;

    @Column(name = "email", length = 120)
    private String email;

    @Column(name = "representante_legal", length = 150)
    private String representanteLegal;

    @Column(name = "representante_tipo_documento", length = 20)
    private String representanteTipoDocumento;

    @Column(name = "representante_numero_documento", length = 20)
    private String representanteNumeroDocumento;

    @Column(name = "logo", columnDefinition = "TEXT")
    private String logo;

    @Column(name = "regimen_laboral", nullable = false, length = 20)
    private String regimenLaboral = "GENERAL";

    @Column(name = "estado", nullable = false, length = 20)
    private String estado = "ACTIVA";

    /** Último día pagado de la suscripción. null = sin control de pago. Ver Suscripcion. */
    @Column(name = "pagado_hasta")
    private LocalDate pagadoHasta;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();

        if (this.estado == null || this.estado.isBlank()) {
            this.estado = "ACTIVA";
        }
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}