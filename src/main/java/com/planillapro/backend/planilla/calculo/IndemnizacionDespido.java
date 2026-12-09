package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.util.Locale;

/**
 * Indemnización por despido arbitrario. No es remunerativa: no paga AFP/ONP ni EsSalud.
 *
 * Régimen general (DS 003-97-TR):
 * - Plazo indeterminado (art. 38): 1.5 remuneraciones por año de servicio; las fracciones
 *   se pagan por dozavos (meses) y treintavos (días). Tope: 12 remuneraciones.
 * - Plazo fijo (art. 76): 1.5 remuneraciones por cada mes que faltaba para terminar el
 *   contrato (los días, por treintavos). Tope: 12 remuneraciones.
 *
 * Ley MYPE (TUO DS 013-2013-PRODUCE), por año de servicio con fracciones por dozavos:
 * - Pequeña empresa: 20 remuneraciones diarias por año. Tope: 120 remuneraciones diarias.
 * - Microempresa: 10 remuneraciones diarias por año. Tope: 90 remuneraciones diarias.
 *
 * Sin indemnización si el despido ocurre dentro del periodo de prueba (3 meses).
 * Remuneración = sueldo + asignación familiar (sin remuneraciones variables).
 */
public final class IndemnizacionDespido {

    public static final String CODIGO = "INDEMNIZACION_DESPIDO";

    private static final BigDecimal UNO_Y_MEDIO = new BigDecimal("1.5");
    private static final BigDecimal DOCE = new BigDecimal("12");
    private static final BigDecimal TREINTA = new BigDecimal("30");
    private static final BigDecimal TRESCIENTOS_SESENTA = new BigDecimal("360");
    private static final int MESES_PERIODO_PRUEBA = 3;

    private IndemnizacionDespido() {
    }

    /**
     * @param fechaFinContrato solo para contratos a plazo fijo del régimen general
     * @return la línea a pagar, o null si no corresponde
     */
    public static LineaCalculo calcular(
            String regimenLaboral,
            boolean plazoFijo,
            BigDecimal remuneracion,
            LocalDate fechaIngreso,
            LocalDate fechaCese,
            LocalDate fechaFinContrato
    ) {
        Period servicio = Period.between(fechaIngreso, fechaCese.plusDays(1));
        if (servicio.toTotalMonths() < MESES_PERIODO_PRUEBA) {
            return null;
        }

        BigDecimal monto;
        BigDecimal tope;
        String detalle;

        if ("MICRO_EMPRESA".equals(regimenLaboral) || "PEQUENA_EMPRESA".equals(regimenLaboral)) {
            int diasPorAnio = "MICRO_EMPRESA".equals(regimenLaboral) ? 10 : 20;
            int topeDias = "MICRO_EMPRESA".equals(regimenLaboral) ? 90 : 120;
            BigDecimal diaria = remuneracion.divide(TREINTA, 10, RoundingMode.HALF_UP);
            int meses = (int) servicio.toTotalMonths();
            monto = diaria.multiply(BigDecimal.valueOf(diasPorAnio))
                    .multiply(BigDecimal.valueOf(meses)).divide(DOCE, 10, RoundingMode.HALF_UP);
            tope = diaria.multiply(BigDecimal.valueOf(topeDias));
            detalle = diasPorAnio + " rem. diarias por año · " + tiempo(servicio.getYears(), servicio.getMonths(), -1)
                    + "\nrem. " + m(remuneracion) + " ÷ 30 × " + diasPorAnio + " × " + meses + "/12";
        } else if (plazoFijo) {
            if (fechaFinContrato == null || !fechaFinContrato.isAfter(fechaCese)) {
                return null;
            }
            Period faltante = Period.between(fechaCese.plusDays(1), fechaFinContrato.plusDays(1));
            int meses = (int) faltante.toTotalMonths();
            int dias = faltante.getDays();
            BigDecimal mensual = remuneracion.multiply(UNO_Y_MEDIO);
            monto = mensual.multiply(BigDecimal.valueOf(meses))
                    .add(mensual.multiply(BigDecimal.valueOf(dias)).divide(TREINTA, 10, RoundingMode.HALF_UP));
            tope = remuneracion.multiply(DOCE);
            detalle = "Plazo fijo · faltaban " + tiempo(0, meses, dias) + " para el fin del contrato"
                    + "\nrem. " + m(remuneracion) + " × 1.5 por mes";
        } else {
            BigDecimal anual = remuneracion.multiply(UNO_Y_MEDIO);
            monto = anual.multiply(BigDecimal.valueOf(servicio.getYears()))
                    .add(anual.multiply(BigDecimal.valueOf(servicio.getMonths())).divide(DOCE, 10, RoundingMode.HALF_UP))
                    .add(anual.multiply(BigDecimal.valueOf(servicio.getDays())).divide(TRESCIENTOS_SESENTA, 10, RoundingMode.HALF_UP));
            tope = remuneracion.multiply(DOCE);
            detalle = tiempo(servicio.getYears(), servicio.getMonths(), servicio.getDays()) + " de servicio"
                    + "\nrem. " + m(remuneracion) + " × 1.5 por año";
        }

        if (monto.compareTo(tope) > 0) {
            monto = tope;
            detalle += " · tope " + m(tope.setScale(2, RoundingMode.HALF_UP));
        }
        monto = monto.setScale(2, RoundingMode.HALF_UP);
        return monto.signum() > 0 ? new LineaCalculo(CODIGO, monto, detalle) : null;
    }

    /** "2 años 3 meses 10 días"; días = -1 para omitirlos. */
    private static String tiempo(int anios, int meses, int dias) {
        StringBuilder sb = new StringBuilder();
        if (anios > 0) {
            sb.append(anios).append(anios == 1 ? " año " : " años ");
        }
        sb.append(meses).append(meses == 1 ? " mes" : " meses");
        if (dias >= 0) {
            sb.append(" ").append(dias).append(dias == 1 ? " día" : " días");
        }
        return sb.toString();
    }

    private static String m(BigDecimal valor) {
        return String.format(Locale.US, "%,.2f", valor);
    }
}
