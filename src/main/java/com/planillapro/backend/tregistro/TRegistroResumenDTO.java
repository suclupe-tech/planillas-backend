package com.planillapro.backend.tregistro;

import java.util.List;

/** Lo que se va a exportar al T-Registro y lo que quedó fuera. */
public record TRegistroResumenDTO(
        String modo,
        Integer anio,
        Integer mes,
        List<Movimiento> altas,
        List<Movimiento> bajas,
        List<String> observaciones,
        List<String> archivos) {

    public record Movimiento(String documento, String nombre, String fecha, String detalle) {
    }
}
