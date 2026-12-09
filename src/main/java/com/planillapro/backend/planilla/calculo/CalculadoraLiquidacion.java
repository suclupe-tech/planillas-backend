package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

/**
 * Liquidación de beneficios sociales al cese.
 *
 * - CTS trunca: desde el inicio del semestre CTS en curso (1 nov o 1 may) hasta el cese.
 * - Gratificación trunca: meses completos desde el 1 ene o 1 jul hasta el cese, más bonificación 9 %.
 * - Vacaciones truncas: récord incompleto desde el último aniversario: RB ÷ 12 × meses + RB ÷ 360 × días.
 * - Vacaciones no gozadas: días ganados y no tomados × RB ÷ 30 (los indica el usuario).
 * - Pequeña empresa y microempresa: 15 días de vacaciones por año → truncas a la mitad.
 * - Microempresa: sin CTS ni gratificación.
 * - Las vacaciones pagan AFP/ONP y EsSalud; CTS y gratificación no.
 *
 * La remuneración de los días trabajados en el mes del cese se paga en la planilla mensual.
 * La indemnización vacacional la agrega DetallePlanillaService (necesita el registro de vacaciones).
 * La indemnización por despido arbitrario también (necesita el motivo y el contrato).
 * Fuera de alcance: remuneraciones variables en vacaciones.
 */
@Component
public class CalculadoraLiquidacion {

    public static final String CTS_TRUNCA = "CTS_TRUNCA";
    public static final String GRATIFICACION_TRUNCA = "GRATIFICACION_TRUNCA";
    public static final String VACACIONES_TRUNCAS = "VACACIONES_TRUNCAS";
    public static final String VACACIONES_NO_GOZADAS = "VACACIONES_NO_GOZADAS";

    public static final Set<String> CONCEPTOS_AUTOMATICOS = Set.of(
            CTS_TRUNCA,
            GRATIFICACION_TRUNCA,
            CalculadoraGratificacion.BONIFICACION_EXTRAORDINARIA,
            VACACIONES_TRUNCAS,
            VACACIONES_NO_GOZADAS,
            IndemnizacionVacacional.CODIGO,
            IndemnizacionDespido.CODIGO,
            CalculadoraPlanilla.ONP,
            CalculadoraPlanilla.AFP_APORTE_OBLIGATORIO,
            CalculadoraPlanilla.AFP_PRIMA_SEGURO,
            CalculadoraPlanilla.AFP_COMISION,
            CalculadoraPlanilla.ESSALUD
    );

    private static final BigDecimal DOCE = new BigDecimal("12");
    private static final BigDecimal TREINTA = new BigDecimal("30");
    private static final BigDecimal TRESCIENTOS_SESENTA = new BigDecimal("360");
    private static final BigDecimal MEDIA = new BigDecimal("0.5");

    private final CalculadoraCts calculadoraCts;
    private final CalculadoraGratificacion calculadoraGratificacion;
    private final CalculadoraPlanilla calculadoraPlanilla;

    public CalculadoraLiquidacion(
            CalculadoraCts calculadoraCts,
            CalculadoraGratificacion calculadoraGratificacion,
            CalculadoraPlanilla calculadoraPlanilla
    ) {
        this.calculadoraCts = calculadoraCts;
        this.calculadoraGratificacion = calculadoraGratificacion;
        this.calculadoraPlanilla = calculadoraPlanilla;
    }

    /**
     * @param gratificacionSemestreCts gratificación ya pagada dentro del semestre CTS en curso
     * @param variablesPorMesCts       remuneraciones variables de cada mes del semestre CTS en curso
     * @param variablesPorMesGrati     remuneraciones variables de cada mes del semestre de gratificación
     * @param promedioVariables        promedio de variables de los 6 meses anteriores al cese (vacaciones)
     */
    public record Datos(
            String regimenLaboral,
            String sistemaPension,
            BigDecimal sueldoBase,
            boolean tieneAsignacionFamiliar,
            LocalDate fechaIngreso,
            LocalDate fechaCese,
            BigDecimal diasVacacionesNoGozadas,
            BigDecimal gratificacionSemestreCts,
            Map<String, List<BigDecimal>> variablesPorMesCts,
            Map<String, List<BigDecimal>> variablesPorMesGrati,
            RemuneracionVariable.Promedio promedioVariables
    ) {
    }

    public List<LineaCalculo> calcular(Datos d, ParametrosCalculo p, BigDecimal bonificacionPorcentaje) {
        List<LineaCalculo> lineas = new ArrayList<>();
        boolean micro = "MICRO_EMPRESA".equals(d.regimenLaboral());

        BigDecimal asignacion = calculadoraPlanilla.asignacionFamiliar(d.regimenLaboral(), d.tieneAsignacionFamiliar(), p);
        // Vacaciones: sueldo + asignación + promedio de variables de los 6 meses anteriores al cese.
        RemuneracionVariable.Promedio variables = d.promedioVariables() == null
                ? RemuneracionVariable.Promedio.CERO : d.promedioVariables();
        BigDecimal rb = d.sueldoBase().add(asignacion).add(variables.total());
        String incluye = variables.total().signum() > 0 ? " (incl. prom. " + variables.detalle() + ")" : "";

        // CTS trunca
        if (!micro) {
            CalculadoraCts.Resultado cts = calculadoraCts.calcular(
                    new CalculadoraCts.Datos(d.regimenLaboral(), d.sueldoBase(), d.tieneAsignacionFamiliar(),
                            d.fechaIngreso(), inicioSemestreCts(d.fechaCese()), d.fechaCese(),
                            d.gratificacionSemestreCts(), d.variablesPorMesCts()),
                    new CalculadoraCts.Parametros(p.rmv(), p.asignacionFamiliarPorcentaje()));
            if (cts != null && cts.monto().signum() > 0) {
                lineas.add(new LineaCalculo(CTS_TRUNCA, cts.monto(), cts.descripcion()));
            }
        }

        // Gratificación trunca (solo meses completos)
        if (!micro) {
            LocalDate inicioGrati = d.fechaCese().getMonthValue() <= 6
                    ? LocalDate.of(d.fechaCese().getYear(), 1, 1)
                    : LocalDate.of(d.fechaCese().getYear(), 7, 1);
            int meses = calculadoraGratificacion.mesesComputables(d.fechaIngreso(), inicioGrati, d.fechaCese());
            List<LineaCalculo> grati = calculadoraGratificacion.calcular(
                    new CalculadoraGratificacion.DatosGratificacion(d.regimenLaboral(), d.sueldoBase(),
                            d.tieneAsignacionFamiliar(), d.fechaIngreso(), inicioGrati, d.fechaCese(),
                            d.variablesPorMesGrati()),
                    new CalculadoraGratificacion.ParametrosGratificacion(p.rmv(), p.asignacionFamiliarPorcentaje(),
                            bonificacionPorcentaje));
            for (LineaCalculo l : grati) {
                if (CalculadoraGratificacion.GRATIFICACION.equals(l.conceptoCodigo())) {
                    String incluyeGrati = l.observacion() != null && l.observacion().contains("incluye prom. ")
                            ? " · " + l.observacion().split("\n")[0].replaceFirst("^Rem\\. computable ", "rem. ")
                            : "";
                    lineas.add(new LineaCalculo(GRATIFICACION_TRUNCA, l.monto(),
                            meses + (meses == 1 ? " mes completo" : " meses completos") + " del semestre" + incluyeGrati));
                } else {
                    lineas.add(l);
                }
            }
        }

        // Vacaciones truncas: récord desde el último aniversario de ingreso.
        BigDecimal baseVacaciones = BigDecimal.ZERO;
        boolean menosDeUnMes = Period.between(d.fechaIngreso(), d.fechaCese().plusDays(1)).toTotalMonths() < 1;
        if (!menosDeUnMes) {
            int anios = Period.between(d.fechaIngreso(), d.fechaCese().plusDays(1)).getYears();
            Period record = Period.between(d.fechaIngreso().plusYears(anios), d.fechaCese().plusDays(1));
            int meses = record.getMonths();
            int dias = record.getDays();

            BigDecimal monto = rb.multiply(BigDecimal.valueOf(meses)).divide(DOCE, 10, RoundingMode.HALF_UP)
                    .add(rb.multiply(BigDecimal.valueOf(dias)).divide(TRESCIENTOS_SESENTA, 10, RoundingMode.HALF_UP));
            boolean quinceDias = !"GENERAL".equals(d.regimenLaboral());
            if (quinceDias) {
                monto = monto.multiply(MEDIA);
            }
            monto = monto.setScale(2, RoundingMode.HALF_UP);

            if (monto.signum() > 0) {
                lineas.add(new LineaCalculo(VACACIONES_TRUNCAS, monto,
                        "Récord " + meses + (meses == 1 ? " mes " : " meses ") + dias + (dias == 1 ? " día" : " días")
                                + " · rem. " + m(rb) + incluye + (quinceDias ? " · 15 días por año" : "")));
                baseVacaciones = baseVacaciones.add(monto);
            }
        }

        // Vacaciones ganadas y no gozadas
        BigDecimal diasPendientes = d.diasVacacionesNoGozadas() == null ? BigDecimal.ZERO : d.diasVacacionesNoGozadas();
        if (diasPendientes.signum() > 0) {
            BigDecimal monto = rb.multiply(diasPendientes).divide(TREINTA, 2, RoundingMode.HALF_UP);
            lineas.add(new LineaCalculo(VACACIONES_NO_GOZADAS, monto,
                    diasPendientes.stripTrailingZeros().toPlainString() + " días · rem. " + m(rb) + incluye + " ÷ 30"));
            baseVacaciones = baseVacaciones.add(monto);
        }

        // Las vacaciones son remuneración: pagan pensión y EsSalud.
        lineas.addAll(calculadoraPlanilla.calcularAportesSobre(d.regimenLaboral(), d.sistemaPension(), baseVacaciones, p));

        return lineas;
    }

    /** Inicio del semestre CTS en curso a la fecha de cese. */
    public static LocalDate inicioSemestreCts(LocalDate cese) {
        int mes = cese.getMonthValue();
        if (mes >= 5 && mes <= 10) {
            return LocalDate.of(cese.getYear(), 5, 1);
        }
        return LocalDate.of(mes >= 11 ? cese.getYear() : cese.getYear() - 1, 11, 1);
    }

    private static String m(BigDecimal valor) {
        return String.format(java.util.Locale.US, "%,.2f", valor);
    }
}
