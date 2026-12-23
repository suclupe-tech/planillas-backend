package com.planillapro.backend.planilla.generacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.Asistencia;
import com.planillapro.backend.asistencia.AsistenciaRepository;
import com.planillapro.backend.horario.ExcepcionDescanso;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.calculo.CalculadoraHorasExtra;
import com.planillapro.backend.planilla.calculo.CalculadoraPlanilla;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.vacacion.Vacacion;
import com.planillapro.backend.vacacion.VacacionRepository;

/** Días laborados, vacaciones y horas extra de un trabajador dentro de un periodo. */
@Component
public class JornadaLaboral {

    /** Mes completo = 30 días, así febrero y los meses de 31 días pagan lo mismo. */
    public static final int DIAS_MES = 30;

    private final VacacionRepository vacacionRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final CalculadoraPlanilla calculadoraPlanilla;
    private final CalculadoraHorasExtra calculadoraHorasExtra;
    private final ParametrosPlanilla parametros;
    private final ExcepcionDescanso excepcionDescanso;

    public JornadaLaboral(VacacionRepository vacacionRepository,
                          AsistenciaRepository asistenciaRepository,
                          CalculadoraPlanilla calculadoraPlanilla,
                          CalculadoraHorasExtra calculadoraHorasExtra,
                          ParametrosPlanilla parametros,
                          ExcepcionDescanso excepcionDescanso) {
        this.excepcionDescanso = excepcionDescanso;
        this.vacacionRepository = vacacionRepository;
        this.asistenciaRepository = asistenciaRepository;
        this.calculadoraPlanilla = calculadoraPlanilla;
        this.calculadoraHorasExtra = calculadoraHorasExtra;
        this.parametros = parametros;
    }

    /** Días trabajados (sin vacaciones) y horas extra de un trabajador en una planilla mensual (para PLAME). */
    public record JornadaMes(int diasTrabajo, CalculadoraHorasExtra.Resultado horasExtra,
                             CalculadoraHorasExtra.Parametros parametros) {
    }

    @Transactional(readOnly = true)
    public JornadaMes jornadaMes(PeriodoPlanilla periodo, Trabajador trabajador) {
        int dias = diasLaborados(periodo, trabajador);
        int vacaciones = Math.min(dias, diasVacaciones(vacacionesEn(periodo, trabajador), periodo, trabajador));
        CalculadoraHorasExtra.Parametros parametrosHorasExtra = parametros.horasExtra(periodo.getFechaFin());
        BigDecimal remuneracion = trabajador.getSueldoBase().add(calculadoraPlanilla.asignacionFamiliar(
                periodo.getEmpresa().getRegimenLaboral(),
                Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()),
                parametros.calculo(trabajador, periodo.getFechaFin())));
        return new JornadaMes(dias - vacaciones,
                calculadoraHorasExtra.calcular(remuneracion, horasExtraPorDia(periodo, trabajador), parametrosHorasExtra),
                parametrosHorasExtra);
    }

    /**
     * Días del periodo mensual en que el trabajador estuvo contratado.
     * Mes completo = 30 días (criterio usual de planillas en Perú).
     * Si ingresó o cesó dentro del mes, se cuentan los días calendario.
     */
    public static Integer diasLaborados(PeriodoPlanilla periodo, Trabajador trabajador) {
        if (!TipoPlanilla.MENSUAL.equalsIgnoreCase(periodo.getTipo())) {
            return null;
        }

        LocalDate desde = periodo.getFechaInicio();
        LocalDate hasta = periodo.getFechaFin();

        if (trabajador.getFechaIngreso() != null && trabajador.getFechaIngreso().isAfter(desde)) {
            desde = trabajador.getFechaIngreso();
        }
        if (trabajador.getFechaCese() != null && trabajador.getFechaCese().isBefore(hasta)) {
            hasta = trabajador.getFechaCese();
        }
        if (desde.isAfter(hasta)) {
            return 0;
        }

        boolean mesCompleto = desde.equals(periodo.getFechaInicio()) && hasta.equals(periodo.getFechaFin());

        return mesCompleto ? DIAS_MES : (int) ChronoUnit.DAYS.between(desde, hasta) + 1;
    }

    /** Sueldo del mes según días laborados: sueldo / 30 × días. */
    public static BigDecimal sueldoProrrateado(BigDecimal sueldoMensual, int diasLaborados) {
        if (diasLaborados >= DIAS_MES) {
            return sueldoMensual;
        }
        return sueldoMensual
                .multiply(BigDecimal.valueOf(diasLaborados))
                .divide(BigDecimal.valueOf(DIAS_MES), 2, RoundingMode.HALF_UP);
    }

    /** Días de vacaciones dentro del periodo y del tiempo contratado. */
    public static int diasVacaciones(List<Vacacion> vacaciones, PeriodoPlanilla periodo, Trabajador trabajador) {
        LocalDate desde = periodo.getFechaInicio();
        LocalDate hasta = periodo.getFechaFin();
        if (trabajador.getFechaIngreso() != null && trabajador.getFechaIngreso().isAfter(desde)) {
            desde = trabajador.getFechaIngreso();
        }
        if (trabajador.getFechaCese() != null && trabajador.getFechaCese().isBefore(hasta)) {
            hasta = trabajador.getFechaCese();
        }
        int total = 0;
        for (Vacacion v : vacaciones) {
            LocalDate inicio = v.getFechaInicio().isBefore(desde) ? desde : v.getFechaInicio();
            LocalDate fin = v.getFechaFin().isAfter(hasta) ? hasta : v.getFechaFin();
            if (!fin.isBefore(inicio)) {
                total += (int) ChronoUnit.DAYS.between(inicio, fin) + 1;
            }
        }
        return total;
    }

    public List<Vacacion> vacacionesEn(PeriodoPlanilla periodo, Trabajador trabajador) {
        return vacacionRepository.findByTrabajadorIdAndFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(
                trabajador.getId(), periodo.getFechaFin(), periodo.getFechaInicio());
    }

    /** Horas extra de cada día del periodo, solo dentro del tiempo en que el trabajador estuvo contratado. */
    public List<BigDecimal> horasExtraPorDia(PeriodoPlanilla periodo, Trabajador trabajador) {
        // Fuera de la jornada máxima no hay sobretiempo (D.S. 007-2002-TR, art. 5; D.S. 008-2002-TR, art. 11).
        if (trabajador.getExclusionJornada() != null) {
            return List.of();
        }
        return asistenciasContratado(periodo, trabajador).stream()
                .map(Asistencia::getHorasExtra)
                .filter(Objects::nonNull)
                .filter(h -> h.signum() > 0)
                .toList();
    }

    /**
     * Horas trabajadas en días de descanso o feriados dentro del periodo y del tiempo contratado.
     * No cuentan las que se compensaron con un descanso sustitutorio (no llevan sobretasa).
     */
    public BigDecimal horasDescanso(PeriodoPlanilla periodo, Trabajador trabajador) {
        return asistenciasContratado(periodo, trabajador).stream()
                .filter(a -> a.getFechaDescansoSustitutorio() == null)
                .filter(a -> !excepcionDescanso.sinRecargo(trabajador, a.getEmpresaId(), a.getFecha()))
                .map(Asistencia::getHorasDescanso)
                .filter(Objects::nonNull)
                .filter(h -> h.signum() > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<Asistencia> asistenciasContratado(PeriodoPlanilla periodo, Trabajador trabajador) {
        return asistenciaRepository
                .findByTrabajadorIdAndFechaBetweenOrderByFechaDesc(
                        trabajador.getId(), periodo.getFechaInicio(), periodo.getFechaFin())
                .stream()
                .filter(a -> trabajador.getFechaIngreso() == null || !a.getFecha().isBefore(trabajador.getFechaIngreso()))
                .filter(a -> trabajador.getFechaCese() == null || !a.getFecha().isAfter(trabajador.getFechaCese()))
                .toList();
    }
}
