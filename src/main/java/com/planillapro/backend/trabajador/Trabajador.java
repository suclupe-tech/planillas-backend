package com.planillapro.backend.trabajador;

import com.planillapro.backend.empresa.Empresa;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(
        name = "trabajador",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_trabajador_empresa_documento",
                        columnNames = {"empresa_id", "tipo_documento", "numero_documento"}
                )
        }
)
public class Trabajador {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @Column(name = "tipo_documento", nullable = false, length = 20)
    private String tipoDocumento;

    @Column(name = "numero_documento", nullable = false, length = 20)
    private String numeroDocumento;

    @Column(name = "nombres", nullable = false, length = 100)
    private String nombres;

    @Column(name = "apellidos", nullable = false, length = 100)
    private String apellidos;

    @Column(name = "fecha_nacimiento")
    private LocalDate fechaNacimiento;

    /** Código del trabajador en el reloj de asistencia (ZKBio Zlink: "ID de persona"). */
    @Column(name = "codigo_marcacion", length = 20)
    private String codigoMarcacion;

    @Column(name = "telefono", length = 20)
    private String telefono;

    @Column(name = "email", length = 120)
    private String email;

    @Column(name = "direccion", length = 250)
    private String direccion;

    @Column(name = "fecha_ingreso", nullable = false)
    private LocalDate fechaIngreso;

    @Column(name = "fecha_cese")
    private LocalDate fechaCese;

    @Column(name = "motivo_cese", length = 40)
    private String motivoCese;

    @Column(name = "cargo", length = 100)
    private String cargo;

    @Column(name = "area", length = 100)
    private String area;

    @Column(name = "tipo_contrato", length = 50)
    private String tipoContrato;

    @Column(name = "regimen_laboral", length = 50)
    private String regimenLaboral;

    @Column(name = "sueldo_base", nullable = false, precision = 12, scale = 2)
    private BigDecimal sueldoBase = BigDecimal.ZERO;

    @Column(name = "sistema_pension", nullable = false, length = 10)
    private String sistemaPension = "ONP";

    @Column(name = "afp", length = 20)
    private String afp;

    @Column(name = "tipo_comision_afp", length = 10)
    private String tipoComisionAfp;

    @Column(name = "cuspp", length = 12)
    private String cuspp;

    @Column(name = "tiene_asignacion_familiar", nullable = false)
    private Boolean tieneAsignacionFamiliar = false;

    // Datos que pide el T-Registro de SUNAT.
    /** M / F. */
    @Column(name = "sexo", length = 1)
    private String sexo;

    /** EJECUTIVO / EMPLEADO / OBRERO (Tabla 24). */
    @Column(name = "categoria_ocupacional", length = 10)
    private String categoriaOcupacional;

    /**
     * Excepción al pago por trabajar el descanso semanal (D.S. 012-92-TR, art. 5): FAMILIAR, DIRECCION,
     * SIN_FISCALIZACION o PARTICIPACION_TARIFA. Null = régimen normal. Los feriados se pagan igual.
     */
    @Column(name = "excepcion_descanso", length = 25)
    private String excepcionDescanso;

    /**
     * No comprendido en la jornada máxima, sin horas extra: DIRECCION, CONFIANZA (sin control efectivo del
     * tiempo de trabajo), SIN_FISCALIZACION o INTERMITENTE (D.S. 007-2002-TR, art. 5; D.S. 008-2002-TR, arts. 10-11).
     */
    @Column(name = "exclusion_jornada", length = 25)
    private String exclusionJornada;

    /** Tabla 30 de SUNAT. */
    @Column(name = "ocupacion_codigo", length = 6)
    private String ocupacionCodigo;

    /** Tabla 9 de SUNAT. */
    @Column(name = "situacion_educativa", length = 2)
    private String situacionEducativa;

    /** Tabla 12 de SUNAT: modalidad del contrato a plazo fijo (3 a 13). */
    @Column(name = "modalidad_contrato", length = 2)
    private String modalidadContrato;

    @Column(name = "discapacidad", nullable = false)
    private Boolean discapacidad = false;

    @Column(name = "estado", nullable = false, length = 20)
    private String estado = "ACTIVO";

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();

        if (this.estado == null || this.estado.isBlank()) {
            this.estado = "ACTIVO";
        }

        if (this.sueldoBase == null) {
            this.sueldoBase = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}