package com.planillapro.backend.planilla.calculo;

import com.planillapro.backend.shared.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Calcula la gratificación de julio o diciembre y su bonificación extraordinaria.
 *
 * Reglas:
 * - Régimen GENERAL: una remuneración completa (sueldo + asignación familiar).
 * - PEQUENA_EMPRESA: media remuneración.
 * - MICRO_EMPRESA: no corresponde gratificación.
 * - Si no trabajó el semestre completo: proporcional a los meses calendario completos.
 * - Bonificación extraordinaria: 9 % de la gratificación (lo que hubiera sido EsSalud).
 * - No se descuenta AFP, ONP ni EsSalud.
 *
 * Fuera de alcance por ahora: remuneraciones variables (horas extra frecuentes,
 * comisiones), trabajadores con EPS (6.75 %), gratificación trunca por cese
 * y renta de 5ta categoría.
 */
@Component
public class CalculadoraGratificacion {

    public static final String GRATIFICACION = "GRATIFICACION";
    public static final String BONIFICACION_EXTRAORDINARIA = "BONIFICACION_EXTRAORDINARIA";

    public static final Set<String> CONCEPTOS_AUTOMATICOS = Set.of(
            GRATIFICACION,
            BONIFICACION_EXTRAORDINARIA
    );

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final BigDecimal SEIS = new BigDecimal("6");
    private static final BigDecimal MEDIA = new BigDecimal("0.5");

    private static final MonthDay INICIO_ENERO = MonthDay.of(1, 1);
    private static final MonthDay FIN_JUNIO = MonthDay.of(6, 30);
    private static final MonthDay INICIO_JULIO = MonthDay.of(7, 1);
    private static final MonthDay FIN_DICIEMBRE = MonthDay.of(12, 31);

    public List<LineaCalculo> calcular(DatosGratificacion datos, ParametrosGratificacion parametros) {
        validarRegimen(datos.regimenLaboral());

        int meses = mesesComputables(datos.fechaIngreso(), datos.inicioSemestre(), datos.finSemestre());

        if (meses == 0) {
            return List.of();
        }

        BigDecimal asignacionFamiliar = BigDecimal.ZERO;

        // Igual que en la planilla mensual: asignación familiar solo en régimen general.
        if ("GENERAL".equals(datos.regimenLaboral()) && datos.tieneAsignacionFamiliar()) {
            asignacionFamiliar = porcentaje(parametros.rmv(), parametros.asignacionFamiliarPorcentaje());
        }

        // Remuneraciones variables pagadas en 3 o más meses del semestre: suma ÷ 6.
        RemuneracionVariable.Promedio variables = RemuneracionVariable.promedio(datos.variablesPorMes());
        BigDecimal remuneracionComputable = datos.sueldoBase().add(asignacionFamiliar).add(variables.total());
        BigDecimal remuneracionMensual = remuneracionComputable;

        if ("PEQUENA_EMPRESA".equals(datos.regimenLaboral())) {
            remuneracionComputable = remuneracionComputable.multiply(MEDIA);
        }

        BigDecimal gratificacion = remuneracionComputable
                .multiply(BigDecimal.valueOf(meses))
                .divide(SEIS, 2, RoundingMode.HALF_UP);

        BigDecimal bonificacion = porcentaje(gratificacion, parametros.bonificacionExtraordinariaPorcentaje());

        List<LineaCalculo> lineas = new ArrayList<>();
        lineas.add(variables.total().signum() > 0
                ? new LineaCalculo(GRATIFICACION, gratificacion,
                        "Rem. computable " + m(remuneracionMensual) + " · incluye prom. " + variables.detalle()
                                + "\n" + meses + (meses == 1 ? " mes" : " meses") + " del semestre")
                : new LineaCalculo(GRATIFICACION, gratificacion));
        lineas.add(new LineaCalculo(BONIFICACION_EXTRAORDINARIA, bonificacion));
        return lineas;
    }

    /** Lanza error si la empresa es microempresa: no está obligada a pagar gratificaciones. */
    public void validarRegimen(String regimenLaboral) {
        if ("MICRO_EMPRESA".equals(regimenLaboral)) {
            throw new BusinessException(
                    "Las microempresas (REMYPE) no están obligadas a pagar gratificaciones");
        }
    }

    /**
     * El periodo de una gratificación debe ser un semestre exacto:
     * 1 de enero a 30 de junio (julio) o 1 de julio a 31 de diciembre (diciembre).
     */
    public void validarSemestre(LocalDate inicio, LocalDate fin) {
        boolean mismoAnio = inicio.getYear() == fin.getYear();
        boolean primerSemestre = MonthDay.from(inicio).equals(INICIO_ENERO) && MonthDay.from(fin).equals(FIN_JUNIO);
        boolean segundoSemestre = MonthDay.from(inicio).equals(INICIO_JULIO) && MonthDay.from(fin).equals(FIN_DICIEMBRE);

        if (!mismoAnio || !(primerSemestre || segundoSemestre)) {
            throw new BusinessException(
                    "Una gratificación debe abarcar del 1 de enero al 30 de junio, "
                            + "o del 1 de julio al 31 de diciembre");
        }
    }

    /**
     * Meses calendario completos trabajados en el semestre (0 a 6).
     * Si ingresó el día 1, ese mes cuenta; si ingresó otro día, empieza a contar el mes siguiente.
     */
    public int mesesComputables(LocalDate fechaIngreso, LocalDate inicioSemestre, LocalDate finSemestre) {
        if (fechaIngreso == null || fechaIngreso.isAfter(finSemestre)) {
            return 0;
        }

        LocalDate desde = fechaIngreso.isAfter(inicioSemestre) ? fechaIngreso : inicioSemestre;

        if (desde.getDayOfMonth() != 1) {
            desde = desde.withDayOfMonth(1).plusMonths(1);
        }

        long meses = ChronoUnit.MONTHS.between(desde, finSemestre.plusDays(1));

        return (int) Math.max(0, Math.min(6, meses));
    }

    private static String m(BigDecimal valor) {
        return String.format(java.util.Locale.US, "%,.2f", valor);
    }

    private BigDecimal porcentaje(BigDecimal base, BigDecimal tasa) {
        return base.multiply(tasa).divide(CIEN, 2, RoundingMode.HALF_UP);
    }

    /** Lo que se necesita del trabajador y del periodo para calcular la gratificación. */
    public record DatosGratificacion(
            String regimenLaboral,
            BigDecimal sueldoBase,
            boolean tieneAsignacionFamiliar,
            LocalDate fechaIngreso,
            LocalDate inicioSemestre,
            LocalDate finSemestre,
            Map<String, List<BigDecimal>> variablesPorMes
    ) {
        /** Sin remuneraciones variables. */
        public DatosGratificacion(String regimenLaboral, BigDecimal sueldoBase, boolean tieneAsignacionFamiliar,
                                  LocalDate fechaIngreso, LocalDate inicioSemestre, LocalDate finSemestre) {
            this(regimenLaboral, sueldoBase, tieneAsignacionFamiliar, fechaIngreso, inicioSemestre, finSemestre, Map.of());
        }
    }

    /** Valores legales vigentes. Porcentajes en puntos (9 = 9 %). */
    public record ParametrosGratificacion(
            BigDecimal rmv,
            BigDecimal asignacionFamiliarPorcentaje,
            BigDecimal bonificacionExtraordinariaPorcentaje
    ) {
    }
}
