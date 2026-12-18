package com.planillapro.backend.asistencia.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Resultado de leer (vista previa) o importar un reporte de Zlink.
 * guardadas = 0 en la vista previa.
 */
public record ImportacionZlinkDTO(
        int total,
        int nuevas,
        int unaMarca,
        int yaRegistradas,
        int sinTrabajador,
        int errores,
        int guardadas,
        BigDecimal horasExtra,
        BigDecimal horasDescanso,
        List<Fila> filas
) {

    /**
     * estado: NUEVA (se guardará), UNA_MARCA (se guarda solo la entrada), YA_REGISTRADA (se omite,
     * no pisa lo registrado a mano), SIN_TRABAJADOR (ningún trabajador tiene ese código), ERROR.
     */
    public record Fila(
            int fila,
            String codigo,
            String nombreArchivo,
            Long trabajadorId,
            String trabajador,
            LocalDate fecha,
            LocalTime entrada,
            LocalTime salida,
            BigDecimal horasTrabajadas,
            BigDecimal horasExtra,
            BigDecimal horasDescanso,
            String estado,
            String detalle
    ) {
    }
}
