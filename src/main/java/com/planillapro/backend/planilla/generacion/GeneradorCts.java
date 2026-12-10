package com.planillapro.backend.planilla.generacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.parametro.ParametroLegalService;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.calculo.CalculadoraCts;
import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion;
import com.planillapro.backend.planilla.calculo.LineaCalculo;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/**
 * CTS del semestre: usa la gratificación y las remuneraciones variables ya registradas
 * en las planillas del mismo semestre.
 */
@Component
public class GeneradorCts implements GeneradorPlanilla {

    private final TrabajadorRepository trabajadorRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final AuditoriaPlanillaService auditoriaPlanillaService;
    private final CalculadoraCts calculadoraCts;
    private final PlanillasAnteriores anteriores;
    private final LineasPlanilla lineasPlanilla;
    private final ParametrosPlanilla parametros;

    public GeneradorCts(TrabajadorRepository trabajadorRepository,
                        PeriodoPlanillaRepository periodoPlanillaRepository,
                        AuditoriaPlanillaService auditoriaPlanillaService,
                        CalculadoraCts calculadoraCts,
                        PlanillasAnteriores anteriores,
                        LineasPlanilla lineasPlanilla,
                        ParametrosPlanilla parametros) {
        this.trabajadorRepository = trabajadorRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.auditoriaPlanillaService = auditoriaPlanillaService;
        this.calculadoraCts = calculadoraCts;
        this.anteriores = anteriores;
        this.lineasPlanilla = lineasPlanilla;
        this.parametros = parametros;
    }

    @Override
    public String tipo() {
        return TipoPlanilla.CTS;
    }

    @Override
    public void generar(PeriodoPlanilla periodo) {
        String regimenLaboral = periodo.getEmpresa().getRegimenLaboral();

        calculadoraCts.validarRegimen(regimenLaboral);
        calculadoraCts.validarSemestre(periodo.getFechaInicio(), periodo.getFechaFin());

        LocalDate fecha = periodo.getFechaFin();
        CalculadoraCts.Parametros parametrosCts = new CalculadoraCts.Parametros(
                parametros.valor(ParametroLegalService.RMV, fecha),
                parametros.valor(ParametroLegalService.ASIGNACION_FAMILIAR_PORCENTAJE, fecha)
        );

        Map<String, ConceptoPlanilla> conceptos = lineasPlanilla.conceptos(Set.of(CalculadoraCts.CTS));

        // Planillas del semestre de las que salen la gratificación y las remuneraciones variables.
        List<PeriodoPlanilla> periodosEmpresa = periodoPlanillaRepository.findByEmpresaId(periodo.getEmpresa().getId());
        List<PeriodoPlanilla> gratificaciones = periodosEmpresa.stream()
                .filter(p -> TipoPlanilla.GRATIFICACION.equalsIgnoreCase(p.getTipo()))
                .filter(p -> Montos.dentroDe(p.getFechaFin(), periodo))
                .toList();
        List<PeriodoPlanilla> mensuales = periodosEmpresa.stream()
                .filter(p -> TipoPlanilla.MENSUAL.equalsIgnoreCase(p.getTipo()))
                .filter(p -> Montos.dentroDe(p.getFechaInicio(), periodo))
                .toList();

        List<Trabajador> trabajadoresActivos = trabajadorRepository
                .findByEmpresaIdAndEstado(periodo.getEmpresa().getId(), "ACTIVO");

        int conCts = 0;
        int sinGratificacion = 0;

        for (Trabajador trabajador : trabajadoresActivos) {
            BigDecimal gratificacion = gratificaciones.stream()
                    .map(p -> anteriores.montoConcepto(p, trabajador, CalculadoraGratificacion.GRATIFICACION))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            CalculadoraCts.Resultado resultado = calculadoraCts.calcular(
                    new CalculadoraCts.Datos(
                            regimenLaboral,
                            trabajador.getSueldoBase(),
                            Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()),
                            trabajador.getFechaIngreso(),
                            periodo.getFechaInicio(),
                            periodo.getFechaFin(),
                            gratificacion,
                            anteriores.variablesPorMes(trabajador, mensuales)
                    ),
                    parametrosCts
            );

            List<LineaCalculo> lineas = List.of();
            if (resultado != null) {
                conCts++;
                if (gratificacion.signum() == 0) {
                    sinGratificacion++;
                }
                lineas = List.of(new LineaCalculo(CalculadoraCts.CTS, resultado.monto(), resultado.descripcion()));
            }

            lineasPlanilla.guardar(periodo, trabajador, anteriores.detalles(periodo, trabajador), lineas, conceptos,
                    Set.of(CalculadoraCts.CTS));
        }

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                null,
                null,
                "GENERAR_PLANILLA",
                "Se calculó la CTS (" + regimenLaboral + "). Trabajadores activos: "
                        + trabajadoresActivos.size()
                        + ". Con CTS: " + conCts
                        + (sinGratificacion > 0
                                ? ". Sin gratificación registrada en el semestre: " + sinGratificacion
                                : "")
                        + "."
        );
    }
}
