package com.planillapro.backend.planilla.generacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.liquidacion.LiquidacionCese;
import com.planillapro.backend.liquidacion.LiquidacionCeseRepository;
import com.planillapro.backend.parametro.ParametroLegalService;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion;
import com.planillapro.backend.planilla.calculo.CalculadoraLiquidacion;
import com.planillapro.backend.planilla.calculo.CalculadoraPlanilla;
import com.planillapro.backend.planilla.calculo.IndemnizacionDespido;
import com.planillapro.backend.planilla.calculo.IndemnizacionVacacional;
import com.planillapro.backend.planilla.calculo.LineaCalculo;
import com.planillapro.backend.planilla.calculo.ParametrosCalculo;
import com.planillapro.backend.planilla.calculo.RemuneracionVariable;
import com.planillapro.backend.planilla.calculo.RentaQuinta;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.vacacion.SaldoVacaciones;
import com.planillapro.backend.vacacion.AcumulacionVacacionesRepository;
import com.planillapro.backend.vacacion.VacacionRepository;

/** Liquidación de un solo trabajador: CTS, gratificación y vacaciones truncas, indemnizaciones y quinta final. */
@Component
public class GeneradorLiquidacion implements GeneradorPlanilla {

    public static final String DESPIDO_ARBITRARIO = "DESPIDO_ARBITRARIO";
    public static final String PLAZO_FIJO = "PLAZO_FIJO";

    private final LiquidacionCeseRepository liquidacionCeseRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final VacacionRepository vacacionRepository;
    private final AcumulacionVacacionesRepository acumulacionRepository;
    private final AuditoriaPlanillaService auditoriaPlanillaService;
    private final CalculadoraLiquidacion calculadoraLiquidacion;
    private final CalculadoraPlanilla calculadoraPlanilla;
    private final PlanillasAnteriores anteriores;
    private final LineasPlanilla lineasPlanilla;
    private final ParametrosPlanilla parametros;

    public GeneradorLiquidacion(LiquidacionCeseRepository liquidacionCeseRepository,
                                PeriodoPlanillaRepository periodoPlanillaRepository,
                                VacacionRepository vacacionRepository,
                            AcumulacionVacacionesRepository acumulacionRepository,
                                AuditoriaPlanillaService auditoriaPlanillaService,
                                CalculadoraLiquidacion calculadoraLiquidacion,
                                CalculadoraPlanilla calculadoraPlanilla,
                                PlanillasAnteriores anteriores,
                                LineasPlanilla lineasPlanilla,
                                ParametrosPlanilla parametros) {
        this.liquidacionCeseRepository = liquidacionCeseRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.vacacionRepository = vacacionRepository;
        this.acumulacionRepository = acumulacionRepository;
        this.auditoriaPlanillaService = auditoriaPlanillaService;
        this.calculadoraLiquidacion = calculadoraLiquidacion;
        this.calculadoraPlanilla = calculadoraPlanilla;
        this.anteriores = anteriores;
        this.lineasPlanilla = lineasPlanilla;
        this.parametros = parametros;
    }

    @Override
    public String tipo() {
        return TipoPlanilla.LIQUIDACION;
    }

    @Override
    public void generar(PeriodoPlanilla periodo) {
        LiquidacionCese liquidacion = liquidacionCeseRepository.findByPeriodoPlanillaId(periodo.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Datos de liquidación no encontrados"));
        Trabajador trabajador = liquidacion.getTrabajador();
        LocalDate cese = liquidacion.getFechaCese();
        String regimenLaboral = periodo.getEmpresa().getRegimenLaboral();

        // Gratificación ya pagada en el semestre CTS en curso.
        LocalDate inicioCts = CalculadoraLiquidacion.inicioSemestreCts(cese);
        List<PeriodoPlanilla> periodosEmpresa = periodoPlanillaRepository.findByEmpresaId(periodo.getEmpresa().getId());
        BigDecimal gratificacion = periodosEmpresa.stream()
                .filter(p -> TipoPlanilla.GRATIFICACION.equalsIgnoreCase(p.getTipo()))
                .filter(p -> !p.getFechaFin().isBefore(inicioCts) && !p.getFechaFin().isAfter(cese))
                .map(p -> anteriores.montoConcepto(p, trabajador, CalculadoraGratificacion.GRATIFICACION))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // Remuneraciones variables: semestre CTS, semestre de gratificación y 6 meses antes del cese.
        LocalDate inicioGrati = cese.getMonthValue() <= 6
                ? LocalDate.of(cese.getYear(), 1, 1) : LocalDate.of(cese.getYear(), 7, 1);
        Map<String, List<BigDecimal>> variablesCts = anteriores.variablesPorMes(trabajador,
                PlanillasAnteriores.mensualesEntre(periodosEmpresa, inicioCts, cese));
        Map<String, List<BigDecimal>> variablesGrati = anteriores.variablesPorMes(trabajador,
                PlanillasAnteriores.mensualesEntre(periodosEmpresa, inicioGrati, cese));
        RemuneracionVariable.Promedio variables = anteriores.promedioSeisMesesAntes(trabajador, periodosEmpresa, cese);

        List<LineaCalculo> lineas = new ArrayList<>(calculadoraLiquidacion.calcular(
                new CalculadoraLiquidacion.Datos(
                        regimenLaboral,
                        trabajador.getSistemaPension(),
                        trabajador.getSueldoBase(),
                        Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()),
                        trabajador.getFechaIngreso(),
                        cese,
                        liquidacion.getDiasVacacionesPendientes(),
                        gratificacion,
                        variablesCts,
                        variablesGrati,
                        variables
                ),
                parametros.calculo(trabajador, cese),
                parametros.valor(ParametroLegalService.BONIFICACION_EXTRAORDINARIA_PORCENTAJE, cese)
        ));

        ParametrosCalculo parametrosCese = parametros.calculo(trabajador, cese);
        BigDecimal remuneracionCese = trabajador.getSueldoBase()
                .add(calculadoraPlanilla.asignacionFamiliar(regimenLaboral,
                        Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()), parametrosCese))
                .add(variables.total());

        LineaCalculo indemnizacion = IndemnizacionVacacional.linea(
                vencimientosSinPagar(trabajador, regimenLaboral, cese, periodosEmpresa), remuneracionCese);
        if (indemnizacion != null) {
            lineas.add(indemnizacion);
        }

        // Indemnización por despido arbitrario (no paga aportes).
        LineaCalculo despido = null;
        if (DESPIDO_ARBITRARIO.equals(liquidacion.getMotivoCese())) {
            despido = IndemnizacionDespido.calcular(regimenLaboral, PLAZO_FIJO.equals(trabajador.getTipoContrato()),
                    remuneracionCese, trabajador.getFechaIngreso(), cese, liquidacion.getFechaFinContrato());
            if (despido != null) {
                lineas.add(despido);
            }
        }

        Set<String> codigosLiquidacion = new HashSet<>(CalculadoraLiquidacion.CONCEPTOS_AUTOMATICOS);
        codigosLiquidacion.add(RentaQuinta.CODIGO);
        Map<String, ConceptoPlanilla> conceptos = lineasPlanilla.conceptos(codigosLiquidacion);
        List<DetallePlanilla> detalles = anteriores.detalles(periodo, trabajador);

        LineaCalculo quinta = quintaFinal(trabajador, cese, periodosEmpresa, lineas, conceptos, detalles,
                codigosLiquidacion);
        if (quinta != null) {
            lineas.add(quinta);
        }

        lineasPlanilla.guardar(periodo, trabajador, detalles, lineas, conceptos, codigosLiquidacion);

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                trabajador,
                null,
                "GENERAR_PLANILLA",
                "Se calculó la liquidación por cese (" + liquidacion.getMotivoCese() + ", " + cese + ")."
                        + (gratificacion.signum() == 0 ? " Sin gratificación registrada en el semestre CTS." : "")
                        + (DESPIDO_ARBITRARIO.equals(liquidacion.getMotivoCese()) && despido == null
                                ? " Sin indemnización por despido: cesó dentro del periodo de prueba (3 meses)." : "")
        );
    }

    /**
     * Indemnización vacacional: años vencidos hasta el cese que no se pagaron en una planilla mensual.
     * Cuenta como pagada si está en una planilla cerrada o de un mes anterior al del cese
     * (la planilla del mes del cese ya no la incluye al regenerarse).
     */
    private List<SaldoVacaciones.Vencimiento> vencimientosSinPagar(
            Trabajador trabajador, String regimenLaboral, LocalDate cese, List<PeriodoPlanilla> periodosEmpresa) {
        return SaldoVacaciones.vencimientos(regimenLaboral,
                        trabajador.getFechaIngreso(), cese,
                        vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajador.getId()),
                        acumulacionRepository.aniosDe(trabajador.getId()))
                .stream()
                .filter(v -> periodosEmpresa.stream()
                        .filter(p -> TipoPlanilla.MENSUAL.equalsIgnoreCase(p.getTipo()))
                        .filter(p -> Montos.dentroDe(v.fechaVencimiento(), p))
                        .filter(p -> "CERRADO".equalsIgnoreCase(p.getEstado())
                                || p.getFechaFin().isBefore(cese.withDayOfMonth(1)))
                        .noneMatch(p -> anteriores.montoConcepto(p, trabajador, IndemnizacionVacacional.CODIGO)
                                .signum() > 0))
                .toList();
    }

    /** Retención final de quinta: impuesto sobre lo percibido en el año (sin proyectar) menos lo retenido. */
    private LineaCalculo quintaFinal(Trabajador trabajador, LocalDate cese, List<PeriodoPlanilla> periodosEmpresa,
                                     List<LineaCalculo> lineas, Map<String, ConceptoPlanilla> conceptos,
                                     List<DetallePlanilla> detalles, Set<String> codigosLiquidacion) {
        BigDecimal percibidoAnio = Montos.afectoQuinta(lineas, conceptos)
                .add(Montos.afectoQuinta(detalles.stream()
                        .filter(d -> !codigosLiquidacion.contains(d.getConceptoPlanilla().getCodigo()))
                        .toList()));
        BigDecimal retenido = BigDecimal.ZERO;
        for (PeriodoPlanilla p : periodosEmpresa) {
            boolean mensual = TipoPlanilla.MENSUAL.equalsIgnoreCase(p.getTipo()) && !p.getFechaInicio().isAfter(cese);
            boolean grati = TipoPlanilla.GRATIFICACION.equalsIgnoreCase(p.getTipo()) && p.getFechaFin().isBefore(cese);
            if (p.getFechaFin().getYear() != cese.getYear() || !(mensual || grati)) {
                continue;
            }
            List<DetallePlanilla> det = anteriores.detalles(p, trabajador);
            percibidoAnio = percibidoAnio.add(Montos.afectoQuinta(det));
            retenido = retenido.add(Montos.montoCodigo(det, RentaQuinta.CODIGO));
        }
        return RentaQuinta.calcularCese(percibidoAnio, parametros.valor(ParametroLegalService.UIT, cese), retenido);
    }
}
