package com.planillapro.backend.periodo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Marca las planillas abiertas que ya se generaron y que un cambio deja con montos viejos.
 * Solo toca las que cruzan las fechas del cambio. Volver a generarla la limpia; cerrarla se bloquea
 * mientras esté marcada (PeriodoPlanillaService.cerrar).
 *
 * Se escribe con SQL (y la entidad lo lee como solo lectura) para que un cambio en otra pantalla no
 * tenga que cargar el periodo, y para que un save() del periodo no pise la marca.
 */
@Component
public class PlanillasDesactualizadas {

    private static final LocalDate SIN_INICIO = LocalDate.of(1900, 1, 1);
    private static final LocalDate SIN_FIN = LocalDate.of(9999, 12, 31);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcTemplate jdbc;

    public PlanillasDesactualizadas(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Qué planillas toca cada clase de cambio (fragmentos fijos de SQL, nunca datos del usuario). */
    private static final String DIRECTAS = "p.tipo NOT IN ('GRATIFICACION', 'CTS')";
    private static final String TODAS = "TRUE";
    private static final String QUE_USAN_MENSUALES = "p.tipo IN ('GRATIFICACION', 'CTS', 'LIQUIDACION')";
    private static final String SOLO_LIQUIDACION = "p.tipo = 'LIQUIDACION'";

    /**
     * Asistencias, horario, feriados y vacaciones: las leen la planilla mensual y la liquidación.
     * La gratificación y la CTS no: toman los montos de las mensuales, y se marcan cuando una
     * mensual se recalcula con otros montos (ver mensualRecalculada).
     */
    public int marcar(Long empresaId, Long trabajadorId, LocalDate fecha, String motivo) {
        return marcar(empresaId, trabajadorId, fecha, fecha, motivo);
    }

    /** Igual, para un rango; null en desde o hasta = sin límite por ese lado. */
    public int marcar(Long empresaId, Long trabajadorId, LocalDate desde, LocalDate hasta, String motivo) {
        return actualizar(DIRECTAS, empresaId, trabajadorId, desde, hasta, motivo);
    }

    /** Datos de pago del trabajador (sueldo, asignación, pensión, ingreso, cese): todas las planillas. */
    public int marcarTodas(Long empresaId, Long trabajadorId, LocalDate desde, LocalDate hasta, String motivo) {
        return actualizar(TODAS, empresaId, trabajadorId, desde, hasta, motivo);
    }

    /**
     * Una mensual se recalculó y sus montos cambiaron. De ella, la gratificación y la CTS solo leen los
     * ingresos variables; la liquidación lee además la quinta, lo retenido y la indemnización vacacional.
     * Si los variables no cambiaron, solo se marca la liquidación.
     */
    public int mensualRecalculada(PeriodoPlanilla mensual, boolean variablesCambiaron) {
        return actualizar(variablesCambiaron ? QUE_USAN_MENSUALES : SOLO_LIQUIDACION, mensual.getEmpresa().getId(), null,
                mensual.getFechaInicio(), mensual.getFechaFin(), "se recalculó la " + mensual.getNombre());
    }

    /**
     * Cambió cómo se calcula un concepto propio (remunerativo, variable o afecto a quinta). Lo leen la
     * planilla que lo usa y las que toman meses anteriores: quinta (meses previos del año), promedios de
     * variables (6 meses), gratificación, CTS y liquidación. Se marcan las abiertas que lo usan o cuyo
     * rango, extendido 12 meses hacia atrás, cruza una planilla que lo usa.
     */
    public int conceptoCambiado(Long empresaId, Long conceptoId, String motivo) {
        if (empresaId == null || conceptoId == null) {
            return 0;
        }
        return jdbc.update("""
                UPDATE periodo_planilla p
                   SET desactualizada_desde = COALESCE(p.desactualizada_desde, ?),
                       cambios_pendientes = p.cambios_pendientes + 1,
                       ultimo_cambio = ?
                 WHERE p.empresa_id = ?
                   AND p.estado = 'ABIERTO'
                   AND EXISTS (SELECT 1 FROM detalle_planilla d WHERE d.periodo_planilla_id = p.id)
                   AND EXISTS (SELECT 1
                                 FROM detalle_planilla d
                                 JOIN periodo_planilla q ON q.id = d.periodo_planilla_id
                                WHERE d.concepto_planilla_id = ?
                                  AND q.empresa_id = p.empresa_id
                                  AND q.fecha_inicio <= p.fecha_fin
                                  AND q.fecha_fin >= CAST(p.fecha_inicio - INTERVAL '12 months' AS DATE))
                """, LocalDateTime.now(), recortar(motivo), empresaId, conceptoId);
    }

    /** Los ingresos variables de la planilla: lo único que la gratificación y la CTS leen de una mensual. */
    public String huellaVariables(Long periodoId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(string_agg(d.trabajador_id || ':' || d.concepto_planilla_id || ':' || d.monto, ','
                                           ORDER BY d.trabajador_id, d.concepto_planilla_id, d.monto), '')
                  FROM detalle_planilla d
                  JOIN concepto_planilla c ON c.id = d.concepto_planilla_id
                 WHERE d.periodo_planilla_id = ? AND d.tipo = 'INGRESO' AND c.es_variable
                """, String.class, periodoId);
    }

    /** Los montos de la planilla, para saber si recalcularla cambió algo. */
    public String huella(Long periodoId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(string_agg(trabajador_id || ':' || concepto_planilla_id || ':' || monto, ','
                                           ORDER BY trabajador_id, concepto_planilla_id), '')
                  FROM detalle_planilla WHERE periodo_planilla_id = ?
                """, String.class, periodoId);
    }

    /**
     * Con trabajadorId, las liquidaciones de otros trabajadores no se marcan.
     *
     * @return cuántas planillas quedaron marcadas
     */
    private int actualizar(String filtroTipo, Long empresaId, Long trabajadorId, LocalDate desde, LocalDate hasta,
                           String motivo) {
        if (empresaId == null) {
            return 0;
        }
        return jdbc.update("""
                UPDATE periodo_planilla p
                   SET desactualizada_desde = COALESCE(p.desactualizada_desde, ?),
                       cambios_pendientes = p.cambios_pendientes + 1,
                       ultimo_cambio = ?
                 WHERE p.empresa_id = ?
                   AND p.estado = 'ABIERTO'
                   AND p.fecha_inicio <= ?
                   AND p.fecha_fin >= ?
                   AND (CAST(? AS BIGINT) IS NULL OR p.trabajador_id IS NULL OR p.trabajador_id = ?)
                   AND EXISTS (SELECT 1 FROM detalle_planilla d WHERE d.periodo_planilla_id = p.id)
                   AND """ + " " + filtroTipo, // el bloque de texto quita el espacio final
                LocalDateTime.now(), recortar(motivo), empresaId,
                hasta == null ? SIN_FIN : hasta, desde == null ? SIN_INICIO : desde,
                trabajadorId, trabajadorId);
    }

    /** Al generar: la planilla quedó al día. */
    public void limpiar(Long periodoId) {
        jdbc.update("""
                UPDATE periodo_planilla
                   SET desactualizada_desde = NULL, cambios_pendientes = 0, ultimo_cambio = NULL
                 WHERE id = ?
                """, periodoId);
    }

    public static String avisoAlCerrar(Integer cambios, String ultimo) {
        int n = cambios == null ? 0 : cambios;
        return "Hubo " + (n == 1 ? "1 cambio" : n + " cambios") + " después de calcular esta planilla"
                + (ultimo == null ? "" : " (el último: " + ultimo + ")")
                + ". Vuelve a calcularla antes de cerrarla, para que pague con los datos actuales.";
    }

    public static String fecha(LocalDate f) {
        return f.format(FECHA);
    }

    public static String rango(LocalDate desde, LocalDate hasta) {
        return desde.equals(hasta) ? "del " + fecha(desde) : "del " + fecha(desde) + " al " + fecha(hasta);
    }

    private static String recortar(String s) {
        return s == null || s.length() <= 300 ? s : s.substring(0, 299) + "…";
    }
}
