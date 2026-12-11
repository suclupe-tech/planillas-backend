package com.planillapro.backend.planilla.generacion;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.parametro.ParametroLegalService;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion;
import com.planillapro.backend.planilla.calculo.LineaCalculo;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/**
 * Planilla de gratificación: no lleva sueldo básico ni descuentos,
 * solo gratificación y bonificación extraordinaria de cada trabajador activo.
 */
@Component
public class GeneradorGratificacion implements GeneradorPlanilla {

    private final TrabajadorRepository trabajadorRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final AuditoriaPlanillaService auditoriaPlanillaService;
    private final CalculadoraGratificacion calculadoraGratificacion;
    private final PlanillasAnteriores anteriores;
    private final LineasPlanilla lineasPlanilla;
    private final ParametrosPlanilla parametros;

    public GeneradorGratificacion(TrabajadorRepository trabajadorRepository,
                                  PeriodoPlanillaRepository periodoPlanillaRepository,
                                  AuditoriaPlanillaService auditoriaPlanillaService,
                                  CalculadoraGratificacion calculadoraGratificacion,
                                  PlanillasAnteriores anteriores,
                                  LineasPlanilla lineasPlanilla,
                                  ParametrosPlanilla parametros) {
        this.trabajadorRepository = trabajadorRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.auditoriaPlanillaService = auditoriaPlanillaService;
        this.calculadoraGratificacion = calculadoraGratificacion;
        this.anteriores = anteriores;
        this.lineasPlanilla = lineasPlanilla;
        this.parametros = parametros;
    }

    @Override
    public String tipo() {
        return TipoPlanilla.GRATIFICACION;
    }

    @Override
    public void generar(PeriodoPlanilla periodo) {
        String regimenLaboral = periodo.getEmpresa().getRegimenLaboral();

        calculadoraGratificacion.validarRegimen(regimenLaboral);
        calculadoraGratificacion.validarSemestre(periodo.getFechaInicio(), periodo.getFechaFin());

        LocalDate fecha = periodo.getFechaFin();
        CalculadoraGratificacion.ParametrosGratificacion parametrosGratificacion =
                new CalculadoraGratificacion.ParametrosGratificacion(
                        parametros.valor(ParametroLegalService.RMV, fecha),
                        parametros.valor(ParametroLegalService.ASIGNACION_FAMILIAR_PORCENTAJE, fecha),
                        parametros.valor(ParametroLegalService.BONIFICACION_EXTRAORDINARIA_PORCENTAJE, fecha)
                );

        Map<String, ConceptoPlanilla> conceptos = lineasPlanilla.conceptos(CalculadoraGratificacion.CONCEPTOS_AUTOMATICOS);

        List<Trabajador> trabajadoresActivos = trabajadorRepository
                .findByEmpresaIdAndEstado(periodo.getEmpresa().getId(), "ACTIVO");

        int conGratificacion = 0;
        List<PeriodoPlanilla> mensualesSemestre = PlanillasAnteriores.mensualesEntre(
                periodoPlanillaRepository.findByEmpresaId(periodo.getEmpresa().getId()),
                periodo.getFechaInicio(), periodo.getFechaFin());

        for (Trabajador trabajador : trabajadoresActivos) {
            List<LineaCalculo> lineas = calculadoraGratificacion.calcular(
                    new CalculadoraGratificacion.DatosGratificacion(
                            regimenLaboral,
                            trabajador.getSueldoBase(),
                            Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()),
                            trabajador.getFechaIngreso(),
                            periodo.getFechaInicio(),
                            periodo.getFechaFin(),
                            anteriores.variablesPorMes(trabajador, mensualesSemestre)
                    ),
                    parametrosGratificacion
            );

            if (!lineas.isEmpty()) {
                conGratificacion++;
            }

            lineasPlanilla.guardar(periodo, trabajador, anteriores.detalles(periodo, trabajador), lineas, conceptos,
                    CalculadoraGratificacion.CONCEPTOS_AUTOMATICOS);
        }

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                null,
                null,
                "GENERAR_PLANILLA",
                "Se calculó la gratificación (" + regimenLaboral + "). Trabajadores activos: "
                        + trabajadoresActivos.size()
                        + ". Con gratificación: "
                        + conGratificacion
                        + "."
        );
    }
}
