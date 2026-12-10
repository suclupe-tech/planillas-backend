package com.planillapro.backend.planilla.generacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.calculo.LineaCalculo;

/** Sumas sobre líneas de planilla que usan varios generadores. */
final class Montos {

    private Montos() {
    }

    /** Ingresos afectos a renta de quinta ya guardados. */
    static BigDecimal afectoQuinta(List<DetallePlanilla> detalles) {
        return detalles.stream()
                .filter(d -> "INGRESO".equals(d.getTipo()))
                .filter(d -> Boolean.TRUE.equals(d.getConceptoPlanilla().getAfectaQuinta()))
                .map(DetallePlanilla::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Ingresos afectos a renta de quinta de líneas recién calculadas. */
    static BigDecimal afectoQuinta(List<LineaCalculo> lineas, Map<String, ConceptoPlanilla> conceptos) {
        return lineas.stream()
                .filter(l -> {
                    ConceptoPlanilla c = conceptos.get(l.conceptoCodigo());
                    return "INGRESO".equals(c.getTipo()) && Boolean.TRUE.equals(c.getAfectaQuinta());
                })
                .map(LineaCalculo::monto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static BigDecimal montoCodigo(List<DetallePlanilla> detalles, String codigo) {
        return detalles.stream()
                .filter(d -> codigo.equals(d.getConceptoPlanilla().getCodigo()))
                .map(DetallePlanilla::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static BigDecimal afecto(Boolean afecta, BigDecimal monto) {
        return Boolean.TRUE.equals(afecta) ? monto : BigDecimal.ZERO;
    }

    static boolean dentroDe(LocalDate fecha, PeriodoPlanilla periodo) {
        return fecha != null && !fecha.isBefore(periodo.getFechaInicio()) && !fecha.isAfter(periodo.getFechaFin());
    }
}
