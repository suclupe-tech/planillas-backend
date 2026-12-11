package com.planillapro.backend.planilla.generacion;

import java.util.List;

import org.springframework.stereotype.Component;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.concepto.ConceptoPlanillaRepository;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.DetallePlanillaRepository;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/** Periodos de otro tipo (no mensual, gratificación, CTS ni liquidación): solo se crea el sueldo básico si falta. */
@Component
public class GeneradorBasico implements GeneradorPlanilla {

    private final TrabajadorRepository trabajadorRepository;
    private final ConceptoPlanillaRepository conceptoPlanillaRepository;
    private final DetallePlanillaRepository detallePlanillaRepository;
    private final AuditoriaPlanillaService auditoriaPlanillaService;

    public GeneradorBasico(TrabajadorRepository trabajadorRepository,
                           ConceptoPlanillaRepository conceptoPlanillaRepository,
                           DetallePlanillaRepository detallePlanillaRepository,
                           AuditoriaPlanillaService auditoriaPlanillaService) {
        this.trabajadorRepository = trabajadorRepository;
        this.conceptoPlanillaRepository = conceptoPlanillaRepository;
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.auditoriaPlanillaService = auditoriaPlanillaService;
    }

    /** Atiende cualquier tipo que no tenga un generador propio. */
    @Override
    public String tipo() {
        return "OTRO";
    }

    @Override
    public void generar(PeriodoPlanilla periodo) {
        List<Trabajador> trabajadores = trabajadorRepository.findByEmpresaIdAndEstado(periodo.getEmpresa().getId(), "ACTIVO");

        ConceptoPlanilla sueldoBasico = conceptoPlanillaRepository.findByCodigo(GeneradorMensual.SUELDO_BASICO)
                .orElseThrow(() -> new ResourceNotFoundException("Concepto SUELDO_BASICO no encontrado"));

        int creados = 0;

        for (Trabajador trabajador : trabajadores) {
            boolean yaExiste = detallePlanillaRepository
                    .existsByPeriodoPlanillaIdAndTrabajadorIdAndConceptoPlanillaId(
                            periodo.getId(), trabajador.getId(), sueldoBasico.getId());

            if (!yaExiste) {
                DetallePlanilla detalle = new DetallePlanilla();
                detalle.setPeriodoPlanilla(periodo);
                detalle.setTrabajador(trabajador);
                detalle.setConceptoPlanilla(sueldoBasico);
                detalle.setTipo(sueldoBasico.getTipo());
                detalle.setMonto(trabajador.getSueldoBase());
                detalle.setObservacion("Generado automáticamente desde sueldo base del trabajador");
                detallePlanillaRepository.save(detalle);
                creados++;
            }
        }

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                null,
                null,
                "GENERAR_PLANILLA",
                "Se generó la planilla automática. Trabajadores activos procesados: "
                        + trabajadores.size()
                        + ". Detalles de sueldo creados: " + creados
                        + ". Periodo no MENSUAL: no se calcularon AFP/ONP ni EsSalud."
        );
    }
}
