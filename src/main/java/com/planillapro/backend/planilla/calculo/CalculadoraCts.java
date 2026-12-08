package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.Period;
import java.util.List;

import org.springframework.stereotype.Component;

import com.planillapro.backend.shared.exception.BusinessException;

/**
 * Compensación por tiempo de servicios (TUO DL 650, DS 001-97-TR).
 *
 * Semestres y depósitos:
 * - 1 nov – 30 abr → se deposita hasta el 15 de mayo.
 * - 1 may – 31 oct → se deposita hasta el 15 de noviembre.
 *
 * Remuneración computable = sueldo + asignación familiar
 *   + 1/6 de la gratificación recibida en el semestre
 *   + promedio de horas extra (si se pagaron en 3 o más meses del semestre: suma ÷ 6).
 *
 * Monto = RC ÷ 12 × meses + RC ÷ 360 × días.
 * - PEQUENA_EMPRESA: la mitad (15 remuneraciones diarias por año).
 * - MICRO_EMPRESA: no corresponde CTS.
 * - Menos de un mes de servicio: no corresponde.
 *
 * Fuera de alcance por ahora: descuento de faltas injustificadas, comisiones
 * y otras remuneraciones variables distintas de horas extra, CTS trunca por cese.
 */
@Component
public class CalculadoraCts {

    public static final String CTS = "CTS";

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final BigDecimal SEIS = new BigDecimal("6");
    private static final BigDecimal DOCE = new BigDecimal("12");
    private static final BigDecimal TRESCIENTOS_SESENTA = new BigDecimal("360");
    private static final BigDecimal MEDIA = new BigDecimal("0.5");
    private static final int MESES_MINIMOS_VARIABLE = 3;

    private static final MonthDay INICIO_NOVIEMBRE = MonthDay.of(11, 1);
    private static final MonthDay FIN_ABRIL = MonthDay.of(4, 30);
    private static final MonthDay INICIO_MAYO = MonthDay.of(5, 1);
    private static final MonthDay FIN_OCTUBRE = MonthDay.of(10, 31);

    /**
     * @param gratificacionSemestre gratificación pagada dentro del semestre (julio o diciembre); 0 si no hubo
     * @param horasExtraPorMes      monto de horas extra de cada planilla mensual del semestre
     */
    public record Datos(
            String regimenLaboral,
            BigDecimal sueldoBase,
            boolean tieneAsignacionFamiliar,
            LocalDate fechaIngreso,
            LocalDate inicioSemestre,
            LocalDate finSemestre,
            BigDecimal gratificacionSemestre,
            List<BigDecimal> horasExtraPorMes
    ) {
    }

    public record Parametros(BigDecimal rmv, BigDecimal asignacionFamiliarPorcentaje) {
    }

    public record Resultado(
            BigDecimal sueldo,
            BigDecimal asignacionFamiliar,
            BigDecimal sextoGratificacion,
            BigDecimal promedioHorasExtra,
            BigDecimal remuneracionComputable,
            int meses,
            int dias,
            boolean mitadPorPequenaEmpresa,
            BigDecimal monto
    ) {

        /** Texto corto para la boleta: de dónde sale el monto. */
        public String descripcion() {
            StringBuilder base = new StringBuilder("Sueldo ").append(m(sueldo));
            if (asignacionFamiliar.signum() > 0) {
                base.append(" + asig. ").append(m(asignacionFamiliar));
            }
            if (sextoGratificacion.signum() > 0) {
                base.append(" + 1/6 grati ").append(m(sextoGratificacion));
            }
            if (promedioHorasExtra.signum() > 0) {
                base.append(" + prom. HE ").append(m(promedioHorasExtra));
            }
            return base
                    + "\nRem. computable " + m(remuneracionComputable)
                    + " · " + meses + (meses == 1 ? " mes " : " meses ") + dias + (dias == 1 ? " día" : " días")
                    + (mitadPorPequenaEmpresa ? " · 50% pequeña empresa" : "");
        }

        private static String m(BigDecimal valor) {
            return String.format(java.util.Locale.US, "%,.2f", valor);
        }
    }

    /**
     * También sirve para la CTS trunca: finSemestre es la fecha de cese.
     *
     * @return null si no corresponde CTS (menos de un mes de servicio).
     */
    public Resultado calcular(Datos datos, Parametros parametros) {
        validarRegimen(datos.regimenLaboral());

        if (datos.fechaIngreso() == null || datos.fechaIngreso().isAfter(datos.finSemestre())) {
            return null;
        }

        LocalDate desde = datos.fechaIngreso().isAfter(datos.inicioSemestre())
                ? datos.fechaIngreso()
                : datos.inicioSemestre();
        Period tiempo = Period.between(desde, datos.finSemestre().plusDays(1));
        int meses = (int) Math.min(6, tiempo.toTotalMonths());
        int dias = meses == 6 ? 0 : tiempo.getDays();

        // El requisito es un mes de servicio en total, no en el semestre:
        // quien cesa a los 10 días del semestre cobra esos 10 días.
        boolean menosDeUnMesDeServicio =
                Period.between(datos.fechaIngreso(), datos.finSemestre().plusDays(1)).toTotalMonths() < 1;

        if (menosDeUnMesDeServicio || (meses == 0 && dias == 0)) {
            return null;
        }

        BigDecimal asignacion = BigDecimal.ZERO;
        if ("GENERAL".equals(datos.regimenLaboral()) && datos.tieneAsignacionFamiliar()) {
            asignacion = parametros.rmv().multiply(parametros.asignacionFamiliarPorcentaje())
                    .divide(CIEN, 2, RoundingMode.HALF_UP);
        }

        BigDecimal grati = datos.gratificacionSemestre() == null ? BigDecimal.ZERO : datos.gratificacionSemestre();
        BigDecimal sextoGrati = grati.divide(SEIS, 2, RoundingMode.HALF_UP);

        BigDecimal promedioHe = BigDecimal.ZERO;
        List<BigDecimal> horasExtra = datos.horasExtraPorMes() == null ? List.of() : datos.horasExtraPorMes();
        long mesesConHe = horasExtra.stream().filter(h -> h != null && h.signum() > 0).count();
        if (mesesConHe >= MESES_MINIMOS_VARIABLE) {
            promedioHe = horasExtra.stream()
                    .filter(h -> h != null && h.signum() > 0)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(SEIS, 2, RoundingMode.HALF_UP);
        }

        BigDecimal rc = datos.sueldoBase().add(asignacion).add(sextoGrati).add(promedioHe);

        BigDecimal monto = rc.multiply(BigDecimal.valueOf(meses)).divide(DOCE, 10, RoundingMode.HALF_UP)
                .add(rc.multiply(BigDecimal.valueOf(dias)).divide(TRESCIENTOS_SESENTA, 10, RoundingMode.HALF_UP));

        boolean pequena = "PEQUENA_EMPRESA".equals(datos.regimenLaboral());
        if (pequena) {
            monto = monto.multiply(MEDIA);
        }

        return new Resultado(datos.sueldoBase(), asignacion, sextoGrati, promedioHe, rc, meses, dias, pequena,
                monto.setScale(2, RoundingMode.HALF_UP));
    }

    public void validarRegimen(String regimenLaboral) {
        if ("MICRO_EMPRESA".equals(regimenLaboral)) {
            throw new BusinessException("Las microempresas (REMYPE) no están obligadas a pagar CTS");
        }
    }

    /** Un periodo de CTS es: 1 nov – 30 abr del año siguiente, o 1 may – 31 oct del mismo año. */
    public void validarSemestre(LocalDate inicio, LocalDate fin) {
        boolean mayo = MonthDay.from(inicio).equals(INICIO_NOVIEMBRE) && MonthDay.from(fin).equals(FIN_ABRIL)
                && fin.getYear() == inicio.getYear() + 1;
        boolean noviembre = MonthDay.from(inicio).equals(INICIO_MAYO) && MonthDay.from(fin).equals(FIN_OCTUBRE)
                && fin.getYear() == inicio.getYear();

        if (!mayo && !noviembre) {
            throw new BusinessException(
                    "Una CTS debe abarcar del 1 de noviembre al 30 de abril (depósito de mayo), "
                            + "o del 1 de mayo al 31 de octubre (depósito de noviembre)");
        }
    }
}
