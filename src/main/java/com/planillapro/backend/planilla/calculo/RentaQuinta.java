package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;

/**
 * Retención mensual del impuesto a la renta de quinta categoría (Reglamento LIR, art. 40).
 *
 * Cada mes:
 * <ol>
 *   <li>Renta bruta anual proyectada = lo percibido en meses anteriores del año + lo ordinario del mes
 *       + remuneración fija × meses que faltan + gratificaciones ordinarias aún no pagadas.</li>
 *   <li>Menos 7 UIT = renta neta. Impuesto anual con la escala 8 % / 14 % / 17 % / 20 % / 30 %
 *       (tramos de 5, 20, 35 y 45 UIT).</li>
 *   <li>Retención = (impuesto anual − retenciones de ciertos meses) ÷ divisor:
 *       enero–marzo ÷ 12; abril, menos ene–mar, ÷ 9; mayo–julio, menos ene–abr, ÷ 8;
 *       agosto, menos ene–jul, ÷ 5; setiembre–noviembre, menos ene–ago, ÷ 4; diciembre, menos ene–nov.</li>
 *   <li>Ingresos extraordinarios del mes (bonos, horas extra, bonificación extraordinaria…):
 *       se suma la diferencia entre el impuesto con y sin ellos, retenida completa en el mes.</li>
 * </ol>
 *
 * Fuera de alcance: ingresos de otros empleadores en el año, las 3 UIT de gastos (las aplica el
 * trabajador en su declaración anual) y la devolución del exceso retenido.
 */
public final class RentaQuinta {

    public static final String CODIGO = "RENTA_QUINTA";

    private static final BigDecimal SIETE = new BigDecimal("7");
    private static final int[] TRAMOS_UIT = {5, 20, 35, 45};
    private static final BigDecimal[] TASAS = {
            new BigDecimal("0.08"), new BigDecimal("0.14"), new BigDecimal("0.17"),
            new BigDecimal("0.20"), new BigDecimal("0.30")};

    private RentaQuinta() {
    }

    /**
     * @param mes                 1–12, mes de la planilla
     * @param remuneracionFija    sueldo + asignación familiar de un mes completo (se proyecta)
     * @param ordinarioMes        lo fijo pagado este mes (sueldo, vacaciones, asignación)
     * @param extraordinarioMes   el resto de ingresos afectos del mes
     * @param percibidoAntes      ingresos afectos de meses anteriores del año (incluye gratificaciones pagadas)
     * @param gratificacionesPendientes gratificaciones ordinarias del año aún no pagadas
     * @param retencionesPorMes   retenciones ya hechas en el año, por mes
     */
    public record Datos(
            int mes,
            BigDecimal uit,
            BigDecimal remuneracionFija,
            BigDecimal ordinarioMes,
            BigDecimal extraordinarioMes,
            BigDecimal percibidoAntes,
            BigDecimal gratificacionesPendientes,
            Map<Integer, BigDecimal> retencionesPorMes
    ) {
    }

    /** null si no corresponde retener. */
    public static LineaCalculo calcular(Datos d) {
        BigDecimal deduccion = d.uit().multiply(SIETE);
        BigDecimal proyeccion = d.percibidoAntes()
                .add(d.ordinarioMes())
                .add(d.remuneracionFija().multiply(BigDecimal.valueOf(12 - d.mes())))
                .add(d.gratificacionesPendientes());

        BigDecimal impuesto = impuestoAnual(proyeccion.subtract(deduccion), d.uit());
        BigDecimal ordinaria = impuesto.subtract(retenidoHasta(d.retencionesPorMes(), mesesARestar(d.mes())))
                .divide(BigDecimal.valueOf(divisor(d.mes())), 2, RoundingMode.HALF_UP)
                .max(BigDecimal.ZERO);

        BigDecimal adicional = BigDecimal.ZERO;
        if (d.extraordinarioMes().signum() > 0) {
            adicional = impuestoAnual(proyeccion.add(d.extraordinarioMes()).subtract(deduccion), d.uit())
                    .subtract(impuesto);
        }

        BigDecimal retencion = ordinaria.add(adicional).setScale(2, RoundingMode.HALF_UP);
        if (retencion.signum() <= 0) {
            return null;
        }
        String detalle = "Proyección anual S/ " + numero(proyeccion.add(d.extraordinarioMes()))
                + " − 7 UIT · impuesto anual S/ "
                + numero(impuestoAnual(proyeccion.add(d.extraordinarioMes()).subtract(deduccion), d.uit()));
        return new LineaCalculo(CODIGO, retencion, detalle);
    }

    /**
     * Retención final cuando el trabajador cesa antes de diciembre: impuesto sobre lo realmente
     * percibido en el año (sin proyectar) menos lo ya retenido.
     */
    public static LineaCalculo calcularCese(BigDecimal percibidoAnio, BigDecimal uit, BigDecimal retenido) {
        BigDecimal impuesto = impuestoAnual(percibidoAnio.subtract(uit.multiply(SIETE)), uit);
        BigDecimal retencion = impuesto.subtract(retenido).setScale(2, RoundingMode.HALF_UP);
        if (retencion.signum() <= 0) {
            return null;
        }
        return new LineaCalculo(CODIGO, retencion, "Renta del año S/ " + numero(percibidoAnio)
                + " − 7 UIT · impuesto S/ " + numero(impuesto) + " − retenido S/ " + numero(retenido));
    }

    /** Escala progresiva acumulativa sobre la renta neta (en soles). */
    public static BigDecimal impuestoAnual(BigDecimal rentaNeta, BigDecimal uit) {
        if (rentaNeta.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal impuesto = BigDecimal.ZERO;
        BigDecimal desde = BigDecimal.ZERO;
        for (int i = 0; i < TASAS.length; i++) {
            BigDecimal hasta = i < TRAMOS_UIT.length ? uit.multiply(BigDecimal.valueOf(TRAMOS_UIT[i])) : null;
            BigDecimal tope = hasta == null ? rentaNeta : rentaNeta.min(hasta);
            if (tope.compareTo(desde) <= 0) {
                break;
            }
            impuesto = impuesto.add(tope.subtract(desde).multiply(TASAS[i]));
            if (hasta == null) {
                break;
            }
            desde = hasta;
        }
        return impuesto.setScale(2, RoundingMode.HALF_UP);
    }

    static int divisor(int mes) {
        if (mes <= 3) return 12;
        if (mes == 4) return 9;
        if (mes <= 7) return 8;
        if (mes == 8) return 5;
        if (mes <= 11) return 4;
        return 1;
    }

    /** Hasta qué mes se restan las retenciones ya hechas (0 = ninguna). */
    static int mesesARestar(int mes) {
        if (mes <= 3) return 0;
        if (mes == 4) return 3;
        if (mes <= 7) return 4;
        if (mes == 8) return 7;
        if (mes <= 11) return 8;
        return 11;
    }

    private static BigDecimal retenidoHasta(Map<Integer, BigDecimal> porMes, int hastaMes) {
        return porMes.entrySet().stream()
                .filter(e -> e.getKey() <= hastaMes)
                .map(Map.Entry::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String numero(BigDecimal valor) {
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US)).format(valor);
    }
}
