package com.planillapro.backend.planilla.generacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.DetallePlanillaRepository;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.calculo.RemuneracionVariable;
import com.planillapro.backend.trabajador.Trabajador;

/** Lo que ya se pagó a un trabajador en otras planillas (base de promedios y beneficios). */
@Component
public class PlanillasAnteriores {

    private final DetallePlanillaRepository detallePlanillaRepository;

    public PlanillasAnteriores(DetallePlanillaRepository detallePlanillaRepository) {
        this.detallePlanillaRepository = detallePlanillaRepository;
    }

    public List<DetallePlanilla> detalles(PeriodoPlanilla periodo, Trabajador trabajador) {
        return detallePlanillaRepository.findByPeriodoPlanillaIdAndTrabajadorId(periodo.getId(), trabajador.getId());
    }

    public BigDecimal montoConcepto(PeriodoPlanilla periodo, Trabajador trabajador, String codigo) {
        return Montos.montoCodigo(detalles(periodo, trabajador), codigo);
    }

    /** Planillas mensuales que empiezan entre desde y hasta (inclusive). */
    public static List<PeriodoPlanilla> mensualesEntre(List<PeriodoPlanilla> periodos, LocalDate desde, LocalDate hasta) {
        return periodos.stream()
                .filter(p -> TipoPlanilla.MENSUAL.equalsIgnoreCase(p.getTipo()))
                .filter(p -> !p.getFechaInicio().isBefore(desde) && !p.getFechaInicio().isAfter(hasta))
                .toList();
    }

    /** Remuneraciones variables pagadas en cada planilla: nombre del concepto → monto de cada mes en que se pagó. */
    public Map<String, List<BigDecimal>> variablesPorMes(Trabajador trabajador, List<PeriodoPlanilla> mensuales) {
        Map<String, List<BigDecimal>> resultado = new LinkedHashMap<>();
        for (PeriodoPlanilla p : mensuales) {
            Map<String, BigDecimal> mes = new LinkedHashMap<>();
            for (DetallePlanilla d : detalles(p, trabajador)) {
                ConceptoPlanilla c = d.getConceptoPlanilla();
                if (Boolean.TRUE.equals(c.getEsVariable()) && "INGRESO".equals(c.getTipo())) {
                    mes.merge(c.getNombre(), d.getMonto(), BigDecimal::add);
                }
            }
            mes.forEach((nombre, monto) -> resultado.computeIfAbsent(nombre, k -> new ArrayList<>()).add(monto));
        }
        return resultado;
    }

    /** Promedio de variables de los 6 meses calendario anteriores al mes de la fecha. */
    public RemuneracionVariable.Promedio promedioSeisMesesAntes(
            Trabajador trabajador, List<PeriodoPlanilla> periodosEmpresa, LocalDate fecha) {
        LocalDate inicioMes = fecha.withDayOfMonth(1);
        return RemuneracionVariable.promedio(variablesPorMes(trabajador,
                mensualesEntre(periodosEmpresa, inicioMes.minusMonths(6), inicioMes.minusDays(1))));
    }
}
