package com.planillapro.backend.vacacion;

import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Saldo de vacaciones a una fecha (DL 713).
 *
 * - Por cada año completo de servicio se ganan 30 días (15 en pequeña y microempresa).
 * - Los días del año k deben gozarse antes del siguiente aniversario; si no, están vencidos
 *   y corresponde indemnización vacacional (art. 23): una remuneración por los días no gozados.
 * - Cada día gozado se imputa al año más antiguo cuyo plazo aún no venció. Un año vencido ya
 *   generó su indemnización: los días que se gocen después cuentan para el año siguiente.
 *
 * No accede a la base de datos.
 */
public final class SaldoVacaciones {

    /**
     * @param diasPorAnio         30 o 15 según régimen
     * @param ganados             días ganados por años completos
     * @param gozados             días ya gozados hasta la fecha
     * @param pendientes          ganados - gozados (negativo = adelantados)
     * @param vencidos            pendientes cuyo plazo para gozarlos ya pasó
     * @param proximoVencimiento  fecha límite para gozar los pendientes aún no vencidos (null si no hay)
     * @param truncos             días acumulados del año en curso (proporcional, informativo)
     */
    public record Resultado(
            int diasPorAnio,
            int aniosCompletos,
            int ganados,
            int gozados,
            int pendientes,
            int vencidos,
            LocalDate proximoVencimiento,
            int truncos
    ) {
    }

    /**
     * Días de un año de servicio que no se gozaron dentro del plazo.
     *
     * @param anio   año de servicio (1 = primer año)
     * @param limite último día para gozarlos; la indemnización se genera al día siguiente
     */
    public record Vencimiento(int anio, LocalDate limite, int dias) {
        public LocalDate fechaVencimiento() {
            return limite.plusDays(1);
        }
    }

    private SaldoVacaciones() {
    }

    public static int diasPorAnio(String regimenLaboral) {
        return "GENERAL".equals(regimenLaboral) || regimenLaboral == null ? 30 : 15;
    }

    public static Resultado calcular(
            String regimenLaboral,
            LocalDate fechaIngreso,
            LocalDate fecha,
            List<Vacacion> vacaciones
    ) {
        int porAnio = diasPorAnio(regimenLaboral);

        if (fechaIngreso == null || fecha.isBefore(fechaIngreso)) {
            return new Resultado(porAnio, 0, 0, 0, 0, 0, null, 0);
        }

        Period servicio = Period.between(fechaIngreso, fecha.plusDays(1));
        int anios = servicio.getYears();
        int ganados = anios * porAnio;
        int gozados = diasGozadosHasta(vacaciones, fecha);
        int pendientes = ganados - gozados;

        int vencidosTotal = vencimientos(regimenLaboral, fechaIngreso, fecha, vacaciones).stream()
                .mapToInt(Vencimiento::dias).sum();
        int vencidos = Math.max(0, Math.min(vencidosTotal, pendientes));

        LocalDate proximo = pendientes > vencidos ? fechaIngreso.plusYears(anios + 1).minusDays(1) : null;

        int mesesAnioEnCurso = (int) servicio.minusYears(anios).toTotalMonths();
        int truncos = mesesAnioEnCurso * porAnio / 12;

        return new Resultado(porAnio, anios, ganados, gozados, pendientes, vencidos, proximo, truncos);
    }

    /** Último día para gozar las vacaciones ganadas en el año de servicio k. */
    public static LocalDate limite(LocalDate fechaIngreso, int anio) {
        return fechaIngreso.plusYears(anio + 1L).minusDays(1);
    }

    /**
     * Años de servicio cuyo plazo para gozar vacaciones venció hasta la fecha (inclusive)
     * con días sin gozar. Solo devuelve los que tienen días > 0.
     */
    public static List<Vencimiento> vencimientos(
            String regimenLaboral,
            LocalDate fechaIngreso,
            LocalDate fecha,
            List<Vacacion> vacaciones
    ) {
        if (fechaIngreso == null || fecha == null) {
            return List.of();
        }
        int porAnio = diasPorAnio(regimenLaboral);

        // Años cuyo plazo ya pasó: limite(k) < fecha.
        int ultimoAnio = 0;
        while (limite(fechaIngreso, ultimoAnio + 1).isBefore(fecha)) {
            ultimoAnio++;
        }
        if (ultimoAnio == 0) {
            return List.of();
        }

        // Imputa cada día gozado al año más antiguo con cupo y plazo vigente.
        Map<Integer, Integer> imputados = new HashMap<>();
        List<LocalDate> dias = new ArrayList<>();
        for (Vacacion v : vacaciones) {
            for (LocalDate d = v.getFechaInicio(); !d.isAfter(v.getFechaFin()) && !d.isAfter(fecha); d = d.plusDays(1)) {
                dias.add(d);
            }
        }
        Collections.sort(dias);
        for (LocalDate d : dias) {
            int anio = 1;
            while (imputados.getOrDefault(anio, 0) >= porAnio || limite(fechaIngreso, anio).isBefore(d)) {
                anio++;
            }
            imputados.merge(anio, 1, Integer::sum);
        }

        List<Vencimiento> resultado = new ArrayList<>();
        for (int anio = 1; anio <= ultimoAnio; anio++) {
            int faltan = porAnio - imputados.getOrDefault(anio, 0);
            if (faltan > 0) {
                resultado.add(new Vencimiento(anio, limite(fechaIngreso, anio), faltan));
            }
        }
        return resultado;
    }

    /** Días gozados hasta la fecha (inclusive); un periodo en curso cuenta solo hasta esa fecha. */
    static int diasGozadosHasta(List<Vacacion> vacaciones, LocalDate fecha) {
        int total = 0;
        for (Vacacion v : vacaciones) {
            if (v.getFechaInicio().isAfter(fecha)) {
                continue;
            }
            LocalDate fin = v.getFechaFin().isAfter(fecha) ? fecha : v.getFechaFin();
            total += (int) ChronoUnit.DAYS.between(v.getFechaInicio(), fin) + 1;
        }
        return total;
    }
}
