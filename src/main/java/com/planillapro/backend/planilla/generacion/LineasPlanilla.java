package com.planillapro.backend.planilla.generacion;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.concepto.ConceptoPlanillaRepository;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.DetallePlanillaRepository;
import com.planillapro.backend.planilla.calculo.LineaCalculo;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;

/** Guarda en la planilla las líneas que calculan los generadores. */
@Component
public class LineasPlanilla {

    private final DetallePlanillaRepository detallePlanillaRepository;
    private final ConceptoPlanillaRepository conceptoPlanillaRepository;

    public LineasPlanilla(DetallePlanillaRepository detallePlanillaRepository,
                          ConceptoPlanillaRepository conceptoPlanillaRepository) {
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.conceptoPlanillaRepository = conceptoPlanillaRepository;
    }

    public Map<String, ConceptoPlanilla> conceptos(Set<String> codigos) {
        return codigos.stream()
                .collect(Collectors.toMap(
                        Function.identity(),
                        codigo -> conceptoPlanillaRepository.findByCodigo(codigo)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                        "Concepto " + codigo + " no encontrado"))
                ));
    }

    /** Crea o actualiza las líneas calculadas y borra las automáticas que ya no aplican (p. ej. pasó de ONP a AFP). */
    public void guardar(
            PeriodoPlanilla periodo,
            Trabajador trabajador,
            List<DetallePlanilla> detallesActuales,
            List<LineaCalculo> lineas,
            Map<String, ConceptoPlanilla> conceptos,
            Set<String> codigosAutomaticos
    ) {
        Set<String> codigosCalculados = lineas.stream()
                .map(LineaCalculo::conceptoCodigo)
                .collect(Collectors.toSet());

        for (DetallePlanilla detalle : detallesActuales) {
            String codigo = detalle.getConceptoPlanilla().getCodigo();

            if (codigosAutomaticos.contains(codigo) && !codigosCalculados.contains(codigo)) {
                detallePlanillaRepository.delete(detalle);
            }
        }

        for (LineaCalculo linea : lineas) {
            ConceptoPlanilla concepto = conceptos.get(linea.conceptoCodigo());

            Optional<DetallePlanilla> existente = detallesActuales.stream()
                    .filter(detalle -> detalle.getConceptoPlanilla().getId().equals(concepto.getId()))
                    .findFirst();

            DetallePlanilla detalle = existente.orElseGet(DetallePlanilla::new);
            detalle.setPeriodoPlanilla(periodo);
            detalle.setTrabajador(trabajador);
            detalle.setConceptoPlanilla(concepto);
            detalle.setTipo(concepto.getTipo());
            detalle.setMonto(linea.monto());
            detalle.setObservacion(linea.observacion() != null ? linea.observacion() : "Calculado automáticamente");

            detallePlanillaRepository.save(detalle);
        }
    }
}
