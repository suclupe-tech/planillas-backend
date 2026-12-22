package com.planillapro.backend.planilla.generacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.parametro.ParametroLegalService;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion;
import com.planillapro.backend.planilla.calculo.CalculadoraHorasExtra;
import com.planillapro.backend.planilla.calculo.CalculadoraPlanilla;
import com.planillapro.backend.planilla.calculo.DatosTrabajadorCalculo;
import com.planillapro.backend.planilla.calculo.IndemnizacionVacacional;
import com.planillapro.backend.planilla.calculo.LineaCalculo;
import com.planillapro.backend.planilla.calculo.ParametrosCalculo;
import com.planillapro.backend.planilla.calculo.RemuneracionVariable;
import com.planillapro.backend.planilla.calculo.RentaQuinta;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.vacacion.SaldoVacaciones;
import com.planillapro.backend.vacacion.Vacacion;
import com.planillapro.backend.vacacion.AcumulacionVacacionesRepository;
import com.planillapro.backend.vacacion.VacacionRepository;

/**
 * Planilla mensual: sueldo por días laborados, vacaciones, horas extra, asignación familiar,
 * AFP/ONP, EsSalud, indemnización vacacional y renta de quinta. Los ingresos registrados a mano
 * se respetan y entran en la base de cálculo según los indicadores de su concepto.
 */
@Component
public class GeneradorMensual implements GeneradorPlanilla {

    public static final String SUELDO_BASICO = "SUELDO_BASICO";
    public static final String REMUNERACION_VACACIONAL = "REMUNERACION_VACACIONAL";

    /** Conceptos que el sistema recalcula en cada planilla mensual (los manuales no se tocan). */
    public static final Set<String> CODIGOS_AUTOMATICOS;

    static {
        Set<String> codigos = new HashSet<>(CalculadoraPlanilla.CONCEPTOS_AUTOMATICOS);
        codigos.add(CalculadoraHorasExtra.HORAS_EXTRA);
        codigos.add(CalculadoraHorasExtra.TRABAJO_DESCANSO);
        codigos.add(SUELDO_BASICO);
        codigos.add(REMUNERACION_VACACIONAL);
        codigos.add(IndemnizacionVacacional.CODIGO);
        codigos.add(RentaQuinta.CODIGO);
        CODIGOS_AUTOMATICOS = Set.copyOf(codigos);
    }

    private static final int DIAS_MES = JornadaLaboral.DIAS_MES;
    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");

    private final TrabajadorRepository trabajadorRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final VacacionRepository vacacionRepository;
    private final AcumulacionVacacionesRepository acumulacionRepository;
    private final AuditoriaPlanillaService auditoriaPlanillaService;
    private final CalculadoraPlanilla calculadoraPlanilla;
    private final CalculadoraHorasExtra calculadoraHorasExtra;
    private final PlanillasAnteriores anteriores;
    private final LineasPlanilla lineasPlanilla;
    private final ParametrosPlanilla parametros;
    private final JornadaLaboral jornada;

    public GeneradorMensual(TrabajadorRepository trabajadorRepository,
                            PeriodoPlanillaRepository periodoPlanillaRepository,
                            VacacionRepository vacacionRepository,
                            AcumulacionVacacionesRepository acumulacionRepository,
                            AuditoriaPlanillaService auditoriaPlanillaService,
                            CalculadoraPlanilla calculadoraPlanilla,
                            CalculadoraHorasExtra calculadoraHorasExtra,
                            PlanillasAnteriores anteriores,
                            LineasPlanilla lineasPlanilla,
                            ParametrosPlanilla parametros,
                            JornadaLaboral jornada) {
        this.trabajadorRepository = trabajadorRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.vacacionRepository = vacacionRepository;
        this.acumulacionRepository = acumulacionRepository;
        this.auditoriaPlanillaService = auditoriaPlanillaService;
        this.calculadoraPlanilla = calculadoraPlanilla;
        this.calculadoraHorasExtra = calculadoraHorasExtra;
        this.anteriores = anteriores;
        this.lineasPlanilla = lineasPlanilla;
        this.parametros = parametros;
        this.jornada = jornada;
    }

    @Override
    public String tipo() {
        return TipoPlanilla.MENSUAL;
    }

    @Override
    public void generar(PeriodoPlanilla periodo) {
        // También entran quienes cesaron dentro del mes: se les pagan los días trabajados
        // (la liquidación cubre solo los beneficios truncos).
        List<Trabajador> trabajadores = trabajadorRepository.findByEmpresaId(periodo.getEmpresa().getId()).stream()
                .filter(t -> "ACTIVO".equals(t.getEstado())
                        || (t.getFechaCese() != null && Montos.dentroDe(t.getFechaCese(), periodo)))
                .toList();

        int conSueldoProrrateado = calcular(periodo, trabajadores);

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                null,
                null,
                "GENERAR_PLANILLA",
                "Se generó la planilla automática. Trabajadores activos procesados: "
                        + trabajadores.size()
                        + ". Se calcularon sueldo, asignación familiar, horas extra, AFP/ONP y EsSalud"
                        + (conSueldoProrrateado > 0
                                ? ". Sueldos prorrateados por días laborados: " + conSueldoProrrateado
                                : "")
                        + "."
        );
    }

    /**
     * Tras agregar, cambiar o quitar un concepto manual en una planilla mensual ya calculada,
     * recalcula al trabajador para que la boleta quede al día.
     */
    public void recalcular(PeriodoPlanilla periodo, Trabajador trabajador) {
        if (!TipoPlanilla.MENSUAL.equalsIgnoreCase(periodo.getTipo())) {
            return;
        }
        boolean calculada = anteriores.detalles(periodo, trabajador).stream()
                .anyMatch(d -> CODIGOS_AUTOMATICOS.contains(d.getConceptoPlanilla().getCodigo()));
        if (calculada) {
            calcular(periodo, List.of(trabajador));
        }
    }

    /** @return cuántos trabajadores tuvieron el sueldo prorrateado (mes incompleto). */
    private int calcular(PeriodoPlanilla periodo, List<Trabajador> trabajadores) {
        int prorrateados = 0;
        // Se usan los valores legales vigentes al cierre del periodo.
        LocalDate fecha = periodo.getFechaFin();
        String regimenLaboral = periodo.getEmpresa().getRegimenLaboral();

        Map<String, ConceptoPlanilla> conceptos = lineasPlanilla.conceptos(CODIGOS_AUTOMATICOS);
        ConceptoPlanilla conceptoHorasExtra = conceptos.get(CalculadoraHorasExtra.HORAS_EXTRA);
        ConceptoPlanilla conceptoSueldo = conceptos.get(SUELDO_BASICO);
        ConceptoPlanilla conceptoVacaciones = conceptos.get(REMUNERACION_VACACIONAL);
        CalculadoraHorasExtra.Parametros parametrosHorasExtra = parametros.horasExtra(fecha);
        List<PeriodoPlanilla> periodosEmpresa = periodoPlanillaRepository.findByEmpresaId(periodo.getEmpresa().getId());

        for (Trabajador trabajador : trabajadores) {
            List<DetallePlanilla> detalles = anteriores.detalles(periodo, trabajador);

            // 0. Sueldo según días laborados. Sin días en el periodo (ingresó después o cesó antes):
            //    no va en esta planilla y se borra lo que se hubiera calculado antes.
            int dias = JornadaLaboral.diasLaborados(periodo, trabajador);

            if (dias == 0) {
                lineasPlanilla.guardar(periodo, trabajador, detalles, List.of(), conceptos, CODIGOS_AUTOMATICOS);
                continue;
            }

            // Los días de vacaciones se pagan como remuneración vacacional, no como sueldo.
            // El total del mes no cambia: sueldo + vacaciones = sueldo de los días contratados.
            List<Vacacion> vacacionesMes = jornada.vacacionesEn(periodo, trabajador);
            int diasVacaciones = Math.min(dias, JornadaLaboral.diasVacaciones(vacacionesMes, periodo, trabajador));
            BigDecimal sueldoDelMes = JornadaLaboral.sueldoProrrateado(trabajador.getSueldoBase(), dias);
            BigDecimal sueldoVacaciones = diasVacaciones == 0 ? BigDecimal.ZERO
                    : JornadaLaboral.sueldoProrrateado(trabajador.getSueldoBase(), diasVacaciones).min(sueldoDelMes);
            BigDecimal sueldo = sueldoDelMes.subtract(sueldoVacaciones);

            // Las vacaciones y la indemnización vacacional incluyen el promedio de variables
            // de los 6 meses anteriores (solo se consulta si hace falta).
            List<SaldoVacaciones.Vencimiento> vencimientos =
                    trabajador.getFechaCese() == null || trabajador.getFechaCese().isAfter(periodo.getFechaFin())
                            ? vencimientosEn(periodo, trabajador, regimenLaboral) : List.of();
            RemuneracionVariable.Promedio variables = diasVacaciones > 0 || !vencimientos.isEmpty()
                    ? anteriores.promedioSeisMesesAntes(trabajador, periodosEmpresa, periodo.getFechaInicio())
                    : RemuneracionVariable.Promedio.CERO;
            BigDecimal remuneracionVacacional = sueldoVacaciones.add(variables.total()
                    .multiply(BigDecimal.valueOf(diasVacaciones))
                    .divide(BigDecimal.valueOf(DIAS_MES), 2, RoundingMode.HALF_UP));
            int diasTrabajo = dias - diasVacaciones;
            String observacionSueldo = null;

            if (dias < DIAS_MES) {
                prorrateados++;
            }
            if (diasTrabajo < DIAS_MES) {
                observacionSueldo = diasTrabajo + " de " + DIAS_MES + " días";
            }

            ParametrosCalculo parametrosCalculo = parametros.calculo(trabajador, fecha);
            boolean tieneHijos = Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar());

            // 1. Horas extra desde asistencia. Se calculan primero porque pagan AFP/ONP y EsSalud.
            //    El valor hora sale del sueldo mensual completo, no del prorrateado.
            BigDecimal remuneracionMensual = trabajador.getSueldoBase()
                    .add(calculadoraPlanilla.asignacionFamiliar(regimenLaboral, tieneHijos, parametrosCalculo));
            CalculadoraHorasExtra.Resultado horasExtra = calculadoraHorasExtra.calcular(
                    remuneracionMensual, jornada.horasExtraPorDia(periodo, trabajador), parametrosHorasExtra);
            BigDecimal montoHorasExtra = horasExtra.monto();

            // 1b. Trabajo en día de descanso: va aparte de las horas extra, con sobretasa del 100 %.
            BigDecimal horasDescanso = jornada.horasDescanso(periodo, trabajador);
            BigDecimal sobretasaDescanso = horasDescanso.signum() > 0 ? parametros.sobretasaDescanso(fecha) : null;
            BigDecimal montoDescanso = horasDescanso.signum() > 0
                    ? calculadoraHorasExtra.calcularDescanso(remuneracionMensual, horasDescanso,
                            sobretasaDescanso, parametrosHorasExtra)
                    : BigDecimal.ZERO;
            ConceptoPlanilla conceptoDescanso = conceptos.get(CalculadoraHorasExtra.TRABAJO_DESCANSO);

            // 2. AFP/ONP, EsSalud y asignación familiar sobre los ingresos + horas extra.
            DatosTrabajadorCalculo datos = new DatosTrabajadorCalculo(
                    regimenLaboral,
                    trabajador.getSistemaPension(),
                    trabajador.getAfp(),
                    trabajador.getTipoComisionAfp(),
                    tieneHijos,
                    sumarIngresosManuales(detalles, ConceptoPlanilla::getAfectaAfpOnp)
                            .add(Montos.afecto(conceptoSueldo.getAfectaAfpOnp(), sueldo))
                            .add(Montos.afecto(conceptoVacaciones.getAfectaAfpOnp(), remuneracionVacacional))
                            .add(Montos.afecto(conceptoHorasExtra.getAfectaAfpOnp(), montoHorasExtra))
                            .add(montoDescanso.signum() > 0
                                    ? Montos.afecto(conceptoDescanso.getAfectaAfpOnp(), montoDescanso) : BigDecimal.ZERO),
                    sumarIngresosManuales(detalles, ConceptoPlanilla::getAfectaEssalud)
                            .add(Montos.afecto(conceptoSueldo.getAfectaEssalud(), sueldo))
                            .add(Montos.afecto(conceptoVacaciones.getAfectaEssalud(), remuneracionVacacional))
                            .add(Montos.afecto(conceptoHorasExtra.getAfectaEssalud(), montoHorasExtra))
                            .add(montoDescanso.signum() > 0
                                    ? Montos.afecto(conceptoDescanso.getAfectaEssalud(), montoDescanso) : BigDecimal.ZERO)
            );

            List<LineaCalculo> lineas = new ArrayList<>();
            if (sueldo.signum() > 0) {
                lineas.add(new LineaCalculo(SUELDO_BASICO, sueldo, observacionSueldo));
            }
            if (remuneracionVacacional.signum() > 0) {
                lineas.add(new LineaCalculo(REMUNERACION_VACACIONAL, remuneracionVacacional,
                        descripcionVacaciones(diasVacaciones, vacacionesMes)
                                + (variables.total().signum() > 0 ? "\nincluye prom. " + variables.detalle() : "")));
            }
            if (montoHorasExtra.signum() > 0) {
                lineas.add(new LineaCalculo(CalculadoraHorasExtra.HORAS_EXTRA, montoHorasExtra,
                        descripcionHorasExtra(horasExtra, parametrosHorasExtra)));
            }
            if (montoDescanso.signum() > 0) {
                lineas.add(new LineaCalculo(CalculadoraHorasExtra.TRABAJO_DESCANSO, montoDescanso,
                        descripcionDescanso(horasDescanso, sobretasaDescanso)));
            }
            // 3. Indemnización vacacional de los años que vencieron en este mes (no paga aportes).
            //    Si cesa dentro de este mes o antes, la paga la liquidación.
            LineaCalculo indemnizacion = IndemnizacionVacacional.linea(vencimientos,
                    remuneracionMensual.add(variables.total()));
            if (indemnizacion != null) {
                lineas.add(indemnizacion);
            }
            lineas.addAll(calculadoraPlanilla.calcular(datos, parametrosCalculo));

            // 4. Retención de renta de quinta categoría sobre todo lo afecto del mes.
            BigDecimal afectoMes = sumarIngresosManuales(detalles, ConceptoPlanilla::getAfectaQuinta)
                    .add(Montos.afectoQuinta(lineas, conceptos));
            BigDecimal ordinarioMes = sueldo.add(sueldoVacaciones).add(lineas.stream()
                    .filter(l -> CalculadoraPlanilla.ASIGNACION_FAMILIAR.equals(l.conceptoCodigo()))
                    .map(LineaCalculo::monto).reduce(BigDecimal.ZERO, BigDecimal::add));
            LineaCalculo quinta = rentaQuinta(periodo, trabajador, periodosEmpresa, remuneracionMensual,
                    ordinarioMes.min(afectoMes), afectoMes.subtract(ordinarioMes).max(BigDecimal.ZERO));
            if (quinta != null) {
                lineas.add(quinta);
            }

            lineasPlanilla.guardar(periodo, trabajador, detalles, lineas, conceptos, CODIGOS_AUTOMATICOS);
        }

        return prorrateados;
    }

    /**
     * Retención de quinta del mes. Usa las planillas mensuales anteriores del mismo año (lo percibido
     * y lo retenido) y las gratificaciones: pagadas (planilla de gratificación de julio o diciembre ya
     * en su mes de pago) o proyectadas. La bonificación extraordinaria se trata como extraordinaria
     * en su mes de pago, por eso no se proyecta.
     */
    private LineaCalculo rentaQuinta(PeriodoPlanilla periodo, Trabajador trabajador,
                                     List<PeriodoPlanilla> periodosEmpresa, BigDecimal remuneracionFija,
                                     BigDecimal ordinarioMes, BigDecimal extraordinarioMes) {
        LocalDate fin = periodo.getFechaFin();
        int anio = fin.getYear();
        int mes = fin.getMonthValue();
        BigDecimal percibido = BigDecimal.ZERO;
        BigDecimal extraordinario = extraordinarioMes;
        Map<Integer, BigDecimal> retenciones = new HashMap<>();

        for (PeriodoPlanilla p : periodosEmpresa) {
            if (!TipoPlanilla.MENSUAL.equalsIgnoreCase(p.getTipo()) || p.getFechaFin().getYear() != anio
                    || !p.getFechaFin().isBefore(periodo.getFechaInicio())) {
                continue;
            }
            List<DetallePlanilla> det = anteriores.detalles(p, trabajador);
            percibido = percibido.add(Montos.afectoQuinta(det));
            retenciones.merge(p.getFechaFin().getMonthValue(), Montos.montoCodigo(det, RentaQuinta.CODIGO), BigDecimal::add);
        }

        String regimen = periodo.getEmpresa().getRegimenLaboral();
        BigDecimal pendientes = BigDecimal.ZERO;
        for (int mesFinSemestre : new int[]{6, 12}) {
            int mesPago = mesFinSemestre == 6 ? 7 : 12;
            Optional<PeriodoPlanilla> grati = periodosEmpresa.stream()
                    .filter(p -> TipoPlanilla.GRATIFICACION.equalsIgnoreCase(p.getTipo()))
                    .filter(p -> p.getFechaFin().getYear() == anio && p.getFechaFin().getMonthValue() == mesFinSemestre)
                    .findFirst();
            if (grati.isPresent() && mesPago <= mes) {
                List<DetallePlanilla> det = anteriores.detalles(grati.get(), trabajador);
                BigDecimal afecto = Montos.afectoQuinta(det);
                if (mesPago == mes) {
                    BigDecimal bono = Montos.montoCodigo(det, CalculadoraGratificacion.BONIFICACION_EXTRAORDINARIA);
                    extraordinario = extraordinario.add(bono);
                    afecto = afecto.subtract(bono);
                }
                percibido = percibido.add(afecto);
            } else if (!"MICRO_EMPRESA".equals(regimen)) {
                int meses = mesesEnSemestre(trabajador.getFechaIngreso(), anio, mesFinSemestre);
                BigDecimal monto = remuneracionFija.multiply(BigDecimal.valueOf(meses))
                        .divide(BigDecimal.valueOf("PEQUENA_EMPRESA".equals(regimen) ? 12 : 6), 2,
                                RoundingMode.HALF_UP);
                pendientes = pendientes.add(monto);
            }
        }

        return RentaQuinta.calcular(new RentaQuinta.Datos(mes,
                parametros.valor(ParametroLegalService.UIT, fin),
                remuneracionFija, ordinarioMes, extraordinario, percibido, pendientes, retenciones));
    }

    /** Meses completos del semestre (que termina en mesFin) desde el ingreso: 0 a 6. */
    static int mesesEnSemestre(LocalDate ingreso, int anio, int mesFin) {
        LocalDate inicio = LocalDate.of(anio, mesFin - 5, 1);
        if (!ingreso.isAfter(inicio)) {
            return 6;
        }
        if (ingreso.getYear() != anio) {
            return 0;
        }
        int meses = mesFin - ingreso.getMonthValue() + (ingreso.getDayOfMonth() == 1 ? 1 : 0);
        return Math.max(0, Math.min(6, meses));
    }

    /** Años de servicio cuyo plazo para gozar vacaciones venció dentro del periodo. */
    private List<SaldoVacaciones.Vencimiento> vencimientosEn(
            PeriodoPlanilla periodo, Trabajador trabajador, String regimenLaboral) {
        return SaldoVacaciones.vencimientos(regimenLaboral, trabajador.getFechaIngreso(), periodo.getFechaFin(),
                        vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajador.getId()),
                        acumulacionRepository.aniosDe(trabajador.getId()))
                .stream()
                .filter(v -> Montos.dentroDe(v.fechaVencimiento(), periodo))
                .toList();
    }

    private static BigDecimal sumarIngresosManuales(
            List<DetallePlanilla> detalles,
            Function<ConceptoPlanilla, Boolean> afecta
    ) {
        return detalles.stream()
                .filter(detalle -> "INGRESO".equals(detalle.getTipo()))
                .filter(detalle -> !CODIGOS_AUTOMATICOS.contains(detalle.getConceptoPlanilla().getCodigo()))
                .filter(detalle -> Boolean.TRUE.equals(afecta.apply(detalle.getConceptoPlanilla())))
                .map(DetallePlanilla::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String descripcionVacaciones(int dias, List<Vacacion> vacaciones) {
        String rangos = vacaciones.stream()
                .map(v -> v.getFechaInicio().format(DIA_MES) + " – " + v.getFechaFin().format(DIA_MES))
                .collect(Collectors.joining(", "));
        return dias + (dias == 1 ? " día de vacaciones (" : " días de vacaciones (") + rangos + ")";
    }

    static String descripcionHorasExtra(CalculadoraHorasExtra.Resultado r, CalculadoraHorasExtra.Parametros p) {
        StringBuilder texto = new StringBuilder();
        if (r.horasTramo1().signum() > 0) {
            texto.append(numero(r.horasTramo1())).append(" h al ").append(numero(p.sobretasaPrimerTramo())).append("%");
        }
        if (r.horasTramo2().signum() > 0) {
            if (texto.length() > 0) {
                texto.append(" + ");
            }
            texto.append(numero(r.horasTramo2())).append(" h al ").append(numero(p.sobretasaSegundoTramo())).append("%");
        }
        return texto.toString();
    }

    static String descripcionDescanso(BigDecimal horas, BigDecimal sobretasa) {
        return numero(horas) + " h en día de descanso o feriado al " + numero(sobretasa) + "%";
    }

    private static String numero(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString();
    }
}
