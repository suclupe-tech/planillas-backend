package com.planillapro.backend.ocupacion;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Tabla 30 de SUNAT: ocupaciones del sector privado, con las categorías en que se pueden usar. */
@Entity
@Table(name = "ocupacion_sunat")
@Getter
@Setter
public class OcupacionSunat {

    @Id
    @Column(name = "codigo", length = 6)
    private String codigo;

    @Column(name = "nombre", nullable = false, length = 200)
    private String nombre;

    @Column(name = "ejecutivo", nullable = false)
    private Boolean ejecutivo;

    @Column(name = "empleado", nullable = false)
    private Boolean empleado;

    @Column(name = "obrero", nullable = false)
    private Boolean obrero;

    public boolean permite(String categoria) {
        return switch (categoria == null ? "" : categoria) {
            case "EJECUTIVO" -> Boolean.TRUE.equals(ejecutivo);
            case "EMPLEADO" -> Boolean.TRUE.equals(empleado);
            case "OBRERO" -> Boolean.TRUE.equals(obrero);
            default -> true;
        };
    }
}
