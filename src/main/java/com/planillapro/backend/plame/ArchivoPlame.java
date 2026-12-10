package com.planillapro.backend.plame;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Archivos de importación del PDT PLAME (Anexo 3 de la Planilla Electrónica, SUNAT):
 * <ul>
 *   <li>Estructura 18 (.rem): tipo doc | número | código Tabla 22 | monto devengado | monto pagado</li>
 *   <li>Estructura 14 (.jor): tipo doc | número | horas ordinarias | minutos | horas sobretiempo | minutos</li>
 * </ul>
 * Campos separados por "|", montos con punto decimal y dos decimales, nombre ffffaaaamm###########.ext.
 */
public final class ArchivoPlame {

    public static final String FORMULARIO = "0601";
    private static final String FIN_LINEA = "\r\n";
    private static final int MAX_HORAS = 360;

    /** Códigos que PLAME calcula por su cuenta: el Anexo 3 prohíbe incluirlos en el .rem. */
    public static final Set<String> NO_IMPORTABLES = Set.of(
            "0100", "0200", "0300", "0400", "0500", "0600", "0603", "0604", "0607", "0610", "0612",
            "0616", "0800", "0802", "0804", "0806", "0808");

    private ArchivoPlame() {
    }

    public record LineaRem(String tipoDocumento, String numeroDocumento, String codigo, BigDecimal monto) {
    }

    public record LineaJor(String tipoDocumento, String numeroDocumento, int minutosOrdinarios, int minutosSobretiempo) {
    }

    /** Suma los montos del mismo trabajador y código; omite ceros y códigos no importables. */
    public static List<LineaRem> agrupar(List<LineaRem> lineas) {
        Map<String, LineaRem> agrupadas = new LinkedHashMap<>();
        for (LineaRem l : lineas) {
            if (NO_IMPORTABLES.contains(l.codigo()) || l.monto() == null || l.monto().signum() == 0) {
                continue;
            }
            agrupadas.merge(l.tipoDocumento() + "|" + l.numeroDocumento() + "|" + l.codigo(), l,
                    (a, b) -> new LineaRem(a.tipoDocumento(), a.numeroDocumento(), a.codigo(), a.monto().add(b.monto())));
        }
        // Agrupado por trabajador (orden estable: respeta el orden de los conceptos).
        return agrupadas.values().stream()
                .sorted(java.util.Comparator.comparing(LineaRem::numeroDocumento))
                .toList();
    }

    /** Contenido del .rem; se asume que lo devengado se pagó en el mismo mes. */
    public static String rem(List<LineaRem> lineas) {
        StringBuilder texto = new StringBuilder();
        for (LineaRem l : agrupar(lineas)) {
            String monto = monto(l.monto());
            texto.append(l.tipoDocumento()).append('|').append(l.numeroDocumento()).append('|')
                    .append(l.codigo()).append('|').append(monto).append('|').append(monto).append('|')
                    .append(FIN_LINEA);
        }
        return texto.toString();
    }

    public static String jor(List<LineaJor> lineas) {
        StringBuilder texto = new StringBuilder();
        for (LineaJor l : lineas) {
            int ordinarios = Math.min(l.minutosOrdinarios(), MAX_HORAS * 60);
            int extra = Math.min(l.minutosSobretiempo(), MAX_HORAS * 60);
            texto.append(l.tipoDocumento()).append('|').append(l.numeroDocumento()).append('|')
                    .append(ordinarios / 60).append('|').append(ordinarios % 60).append('|')
                    .append(extra / 60).append('|').append(extra % 60).append('|')
                    .append(FIN_LINEA);
        }
        return texto.toString();
    }

    /** Tabla 3 de SUNAT; null si el tipo no se puede declarar. */
    public static String tipoDocumento(String tipo) {
        if (tipo == null) {
            return null;
        }
        return switch (tipo.trim().toUpperCase()) {
            case "DNI" -> "01";
            case "CE", "CARNET DE EXTRANJERIA", "CARNÉ DE EXTRANJERÍA" -> "04";
            case "PASAPORTE" -> "07";
            default -> null;
        };
    }

    public static String nombre(String ruc, int anio, int mes, String extension) {
        return FORMULARIO + anio + String.format("%02d", mes) + ruc + "." + extension;
    }

    static String monto(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
