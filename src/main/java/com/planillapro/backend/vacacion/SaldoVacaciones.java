package com.planillapro.backend.vacacion;

import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Saldo de vacaciones a una fecha (DL 713).
 *
 * - Por cada año completo de servicio se ganan 30 días (15 en pequeña y microempresa).
 * - Los días del año k deben gozarse antes del siguiente aniversario; si no, están vencidos
 *   y corresponde indemnización vacacional (art. 23): una remuneración por los días no gozados.
 * - Con acuerdo escrito de acumulación (art. 18) el plazo de ese año se extiende al del siguiente.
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
        return calcular(regimenLaboral, fechaIngreso, fecha, vacaciones, Set.of());
    }

    /** @param acumulaciones años de servicio con acuerdo escrito de acumulación (DL 713, art. 18) */
    public static Resultado calcular(
            String regimenLaboral,
            LocalDate fechaIngreso,
            LocalDate fecha,
            List<Vacacion> vacaciones,
            Collection<Integer> acumulaciones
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

        int vencidosTotal = vencimientos(regimenLaboral, fechaIngreso, fecha, vacaciones, acumulaciones).stream()
                .mapToInt(Vencimiento::dias).sum();
        int vencidos = Math.max(0, Math.min(vencidosTotal, pendientes));

        LocalDate proximo = pendientes > vencidos
                ? proximoLimite(regimenLaboral, fechaIngreso, fecha, anios, vacaciones, acumulaciones)
                : null;

        int mesesAnioEnCurso = (int) servicio.minusYears(anios).toTotalMonths();
        int truncos = mesesAnioEnCurso * porAnio / 12;

        return new Resultado(porAnio, anios, ganados, gozados, pendientes, vencidos, proximo, truncos);
    }

    /**
     * Plazo del año más antiguo que aún tiene días por gozar y no venció. Sin acumulación es siempre
     * el del último año ganado; con acumulación vigente puede ser el plazo extendido.
     */
    private static LocalDate proximoLimite(String regimenLaboral, LocalDate fechaIngreso, LocalDate fecha, int anios,
                                           List<Vacacion> vacaciones, Collection<Integer> acumulaciones) {
        int porAnio = diasPorAnio(regimenLaboral);
        Set<Integer> vigentes = acumulacionesVigentes(regimenLaboral, fechaIngreso, vacaciones, acumulaciones);
        Map<Integer, Integer> usados = new HashMap<>();
        for (Map.Entry<LocalDate, Integer> e : imputar(fechaIngreso, porAnio, vacaciones, vigentes).entrySet()) {
            if (!e.getKey().isAfter(fecha)) {
                usados.merge(e.getValue(), 1, Integer::sum);
            }
        }
        for (int anio = 1; anio <= anios; anio++) {
            LocalDate limite = limite(fechaIngreso, anio, vigentes);
            if (!limite.isBefore(fecha) && usados.getOrDefault(anio, 0) < porAnio) {
                return limite;
            }
        }
        return limite(fechaIngreso, anios);
    }

    /** Último día para gozar las vacaciones ganadas en el año de servicio k. */
    public static LocalDate limite(LocalDate fechaIngreso, int anio) {
        return fechaIngreso.plusYears(anio + 1L).minusDays(1);
    }

    /** Con acumulación vigente, el año k se goza junto con el siguiente: su plazo se extiende un año. */
    static LocalDate limite(LocalDate fechaIngreso, int anio, Set<Integer> vigentes) {
        return vigentes.contains(anio) ? limite(fechaIngreso, anio + 1) : limite(fechaIngreso, anio);
    }

    /**
     * Acuerdos de acumulación que surten efecto (DL 713, art. 18): el trabajador debe gozar al menos
     * un descanso de siete días seguidos de ese año dentro de su plazo normal. Cuenta lo registrado,
     * aunque sea a futuro. Un acuerdo que no cumple se ignora y el año vence como siempre.
     */
    public static Set<Integer> acumulacionesVigentes(
            String regimenLaboral,
            LocalDate fechaIngreso,
            List<Vacacion> vacaciones,
            Collection<Integer> acumulaciones
    ) {
        if (fechaIngreso == null || acumulaciones == null || acumulaciones.isEmpty()) {
            return Set.of();
        }
        int porAnio = diasPorAnio(regimenLaboral);
        Set<Integer> vigentes = new TreeSet<>(acumulaciones);
        boolean cambio = true;
        while (cambio) {
            Map<LocalDate, Integer> imputacion = imputar(fechaIngreso, porAnio, vacaciones, vigentes);
            cambio = vigentes.removeIf(anio -> tramoMasLargo(imputacion, anio, limite(fechaIngreso, anio)) < 7);
        }
        return vigentes;
    }

    /** Mayor cantidad de días seguidos imputados al año, hasta la fecha indicada. */
    private static int tramoMasLargo(Map<LocalDate, Integer> imputacion, int anio, LocalDate hasta) {
        int mayor = 0;
        int actual = 0;
        LocalDate anterior = null;
        for (Map.Entry<LocalDate, Integer> e : imputacion.entrySet()) {
            if (e.getValue() != anio || e.getKey().isAfter(hasta)) {
                continue;
            }
            actual = anterior != null && e.getKey().equals(anterior.plusDays(1)) ? actual + 1 : 1;
            mayor = Math.max(mayor, actual);
            anterior = e.getKey();
        }
        return mayor;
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
        return vencimientos(regimenLaboral, fechaIngreso, fecha, vacaciones, Set.of());
    }

    /** @param acumulaciones años de servicio con acuerdo escrito de acumulación (DL 713, art. 18) */
    public static List<Vencimiento> vencimientos(
            String regimenLaboral,
            LocalDate fechaIngreso,
            LocalDate fecha,
            List<Vacacion> vacaciones,
            Collection<Integer> acumulaciones
    ) {
        if (fechaIngreso == null || fecha == null) {
            return List.of();
        }
        int porAnio = diasPorAnio(regimenLaboral);
        Set<Integer> vigentes = acumulacionesVigentes(regimenLaboral, fechaIngreso, vacaciones, acumulaciones);

        // Años cuyo plazo normal ya pasó; los acumulados se revisan con su plazo extendido.
        int ultimoAnio = 0;
        while (limite(fechaIngreso, ultimoAnio + 1).isBefore(fecha)) {
            ultimoAnio++;
        }
        if (ultimoAnio == 0) {
            return List.of();
        }

        Map<Integer, Integer> imputados = new HashMap<>();
        for (Map.Entry<LocalDate, Integer> e : imputar(fechaIngreso, porAnio, vacaciones, vigentes).entrySet()) {
            if (!e.getKey().isAfter(fecha)) {
                imputados.merge(e.getValue(), 1, Integer::sum);
            }
        }

        List<Vencimiento> resultado = new ArrayList<>();
        for (int anio = 1; anio <= ultimoAnio; anio++) {
            LocalDate limite = limite(fechaIngreso, anio, vigentes);
            int faltan = porAnio - imputados.getOrDefault(anio, 0);
            if (faltan > 0 && limite.isBefore(fecha)) {
                resultado.add(new Vencimiento(anio, limite, faltan));
            }
        }
        return resultado;
    }

    /**
     * Año de servicio al que se imputa cada día gozado: el más antiguo con cupo y plazo vigente.
     * Un día no cambia de año por los días que vengan después, así que se puede imputar todo
     * el historial y luego filtrar por fecha.
     */
    static Map<LocalDate, Integer> imputar(LocalDate fechaIngreso, int porAnio, List<Vacacion> vacaciones) {
        return imputar(fechaIngreso, porAnio, vacaciones, Set.of());
    }

    static Map<LocalDate, Integer> imputar(
            LocalDate fechaIngreso, int porAnio, List<Vacacion> vacaciones, Set<Integer> vigentes) {
        List<LocalDate> dias = new ArrayList<>();
        for (Vacacion v : vacaciones) {
            for (LocalDate d = v.getFechaInicio(); !d.isAfter(v.getFechaFin()); d = d.plusDays(1)) {
                dias.add(d);
            }
        }
        Collections.sort(dias);

        Map<LocalDate, Integer> resultado = new TreeMap<>();
        Map<Integer, Integer> usados = new HashMap<>();
        for (LocalDate d : dias) {
            int anio = 1;
            while (usados.getOrDefault(anio, 0) >= porAnio || limite(fechaIngreso, anio, vigentes).isBefore(d)) {
                anio++;
            }
            usados.merge(anio, 1, Integer::sum);
            resultado.put(d, anio);
        }
        return resultado;
    }

    /**
     * Fraccionamiento del descanso vacacional (D.S. 002-2019-TR, art. 8). De los 30 días de cada año:
     * un bloque de al menos 15 días seguidos, o dos tramos de al menos 7 y 8 días; el resto en tramos
     * de 1 día o más. El orden es libre (art. 8 iii), así que solo se rechaza un periodo que deja ese
     * bloque imposible de completar con los días que quedan del año.
     *
     * Solo aplica al régimen general: los regímenes especiales tienen sus propias reglas (art. 3.2).
     *
     * @param vacaciones todas las vacaciones del trabajador, incluida la nueva
     * @return el mensaje de error, o null si el fraccionamiento es posible
     */
    public static String validarFraccionamiento(
            String regimenLaboral,
            LocalDate fechaIngreso,
            List<Vacacion> vacaciones,
            Vacacion nueva
    ) {
        return validarFraccionamiento(regimenLaboral, fechaIngreso, vacaciones, nueva, Set.of());
    }

    public static String validarFraccionamiento(
            String regimenLaboral,
            LocalDate fechaIngreso,
            List<Vacacion> vacaciones,
            Vacacion nueva,
            Collection<Integer> acumulaciones
    ) {
        if (fechaIngreso == null || diasPorAnio(regimenLaboral) != 30) {
            return null;
        }
        Map<LocalDate, Integer> imputacion = imputar(fechaIngreso, 30, vacaciones,
                acumulacionesVigentes(regimenLaboral, fechaIngreso, vacaciones, acumulaciones));

        Set<Integer> aniosNuevos = new TreeSet<>();
        for (LocalDate d = nueva.getFechaInicio(); !d.isAfter(nueva.getFechaFin()); d = d.plusDays(1)) {
            aniosNuevos.add(imputacion.get(d));
        }

        for (int anio : aniosNuevos) {
            // Tramos = días seguidos imputados a ese año (dos registros pegados cuentan como uno).
            List<Integer> tramos = new ArrayList<>();
            LocalDate anterior = null;
            for (Map.Entry<LocalDate, Integer> e : imputacion.entrySet()) {
                if (e.getValue() != anio) {
                    continue;
                }
                if (anterior != null && e.getKey().equals(anterior.plusDays(1))) {
                    tramos.set(tramos.size() - 1, tramos.get(tramos.size() - 1) + 1);
                } else {
                    tramos.add(1);
                }
                anterior = e.getKey();
            }

            int usados = tramos.stream().mapToInt(Integer::intValue).sum();
            int mayor = tramos.stream().mapToInt(Integer::intValue).max().orElse(0);
            long deSiete = tramos.stream().filter(t -> t >= 7).count();
            if (mayor >= 15 || (deSiete >= 2 && mayor >= 8)) {
                continue;
            }

            int faltan = mayor >= 8 ? 7 : mayor == 7 ? 8 : 15;
            int quedan = 30 - usados;
            if (quedan < faltan) {
                return "Con este periodo no se puede completar el bloque principal de vacaciones del año "
                        + anio + " de servicio: 15 días seguidos, o dos tramos de al menos 7 y 8 días "
                        + "(D.S. 002-2019-TR, art. 8). Ese año solo quedarían " + quedan + " días; "
                        + "registra un periodo más largo.";
            }
        }
        return null;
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
