package com.planillapro.backend.horario;

import java.time.LocalDate;

import org.springframework.stereotype.Component;

import com.planillapro.backend.trabajador.Trabajador;

/**
 * D.S. 012-92-TR, art. 5: "ni el descanso sustitutorio ni el pago por descanso semanal obligatorio omitido son
 * exigibles" para familiares, personal de dirección o inspección, quienes trabajan sin fiscalización superior
 * inmediata y quienes perciben el 30 % o más de la tarifa del servicio.
 * Solo alcanza al descanso semanal: si ese día también era feriado, se paga (D.Leg. 713, art. 9).
 */
@Component
public class ExcepcionDescanso {

    private final HorarioEmpresaService horarioEmpresaService;
    private final FeriadoRepository feriadoRepository;

    public ExcepcionDescanso(HorarioEmpresaService horarioEmpresaService, FeriadoRepository feriadoRepository) {
        this.horarioEmpresaService = horarioEmpresaService;
        this.feriadoRepository = feriadoRepository;
    }

    /** Si lo trabajado ese día en descanso no lleva la sobretasa del 100 %. */
    public boolean sinRecargo(Trabajador trabajador, Long empresaId, LocalDate fecha) {
        return trabajador != null
                && trabajador.getExcepcionDescanso() != null
                && horarioEmpresaService.esDescansoSemanal(empresaId, fecha)
                && !feriadoRepository.esFeriado(empresaId, fecha);
    }
}
