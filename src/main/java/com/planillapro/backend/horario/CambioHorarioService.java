package com.planillapro.backend.horario;

import com.planillapro.backend.periodo.PlanillasDesactualizadas;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.AsistenciaService;
import com.planillapro.backend.asistencia.AuditoriaAsistencia;
import com.planillapro.backend.horario.HorarioEmpresaService.Vigencia;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;

/**
 * Cambiar el horario y, en la misma transacción, poner al día las asistencias de las fechas que cubre:
 * recalcular sus horas y quitar los días libres a cambio que ahora caen en un día de descanso.
 * Va aparte porque AsistenciaService ya depende de HorarioEmpresaService.
 */
@Service
public class CambioHorarioService {

    private final HorarioEmpresaService horarioEmpresaService;
    private final AsistenciaService asistenciaService;
    private final AuditoriaAsistencia auditoria;
    private final PlanillasDesactualizadas planillas;

    private static final String[] DIAS = {"Lu", "Ma", "Mi", "Ju", "Vi", "Sá", "Do"};

    public CambioHorarioService(HorarioEmpresaService horarioEmpresaService, AsistenciaService asistenciaService,
                                AuditoriaAsistencia auditoria, PlanillasDesactualizadas planillas) {
        this.planillas = planillas;
        this.horarioEmpresaService = horarioEmpresaService;
        this.asistenciaService = asistenciaService;
        this.auditoria = auditoria;
    }

    @Transactional
    public HorarioEmpresaDTO guardar(Long empresaId, HorarioEmpresaDTO request) {
        return guardar(empresaId, request, HorarioEmpresaService.hoy());
    }

    @Transactional
    HorarioEmpresaDTO guardar(Long empresaId, HorarioEmpresaDTO request, LocalDate hoy) {
        Vigencia v = horarioEmpresaService.guardar(empresaId, request, hoy); // valida el acceso
        HorarioEmpresaDTO r = ponerAlDia(empresaId, v, hoy);
        String programado = v.desde().isAfter(hoy) ? " (programado)" : "";
        auditoria.deEmpresa(empresaId, "CAMBIAR_HORARIO", "Rige " + desde(v) + programado + ": "
                + diferencias(v.antes(), v.despues()) + " · " + efectos(r));
        marcarPlanillas(empresaId, v, "cambió el horario " + desde(v));
        return r;
    }

    @Transactional
    public HorarioEmpresaDTO cancelarProgramado(Long empresaId, LocalDate desde) {
        return cancelarProgramado(empresaId, desde, HorarioEmpresaService.hoy());
    }

    @Transactional
    HorarioEmpresaDTO cancelarProgramado(Long empresaId, LocalDate desde, LocalDate hoy) {
        Vigencia v = horarioEmpresaService.cancelarProgramado(empresaId, desde, hoy); // valida el acceso
        HorarioEmpresaDTO r = ponerAlDia(empresaId, v, hoy);
        auditoria.deEmpresa(empresaId, "CANCELAR_HORARIO_PROGRAMADO", "Iba a regir " + desde(v) + ": "
                + diferencias(v.despues(), v.antes()) + "; sigue el horario anterior · " + efectos(r));
        marcarPlanillas(empresaId, v, "se canceló el cambio de horario que iba a regir " + desde(v));
        return r;
    }

    /** El horario fija el valor de la hora y las horas extra: toca las planillas de su vigencia. */
    private void marcarPlanillas(Long empresaId, Vigencia v, String motivo) {
        if (!mismosDias(v.antes(), v.despues())) {
            planillas.marcar(empresaId, null, v.desde(), v.hasta(), motivo);
        }
    }

    private static boolean mismosDias(List<DiaHorarioDTO> a, List<DiaHorarioDTO> b) {
        return "sin cambios en los días".equals(diferencias(a, b));
    }

    private static String desde(Vigencia v) {
        return v.desde().equals(HorarioEmpresaService.INICIO) ? "desde el inicio"
                : "desde el " + AuditoriaAsistencia.fecha(v.desde());
    }

    /** "Lu 8 → 9 h, Sá 8 h → descanso" (o "sin cambios en los días" si es igual). */
    static String diferencias(List<DiaHorarioDTO> antes, List<DiaHorarioDTO> despues) {
        List<String> cambios = new java.util.ArrayList<>();
        for (DiaHorarioDTO d : despues) {
            DiaHorarioDTO a = antes.stream().filter(x -> x.diaSemana().equals(d.diaSemana())).findFirst().orElse(null);
            String nombre = DIAS[d.diaSemana() - 1];
            if (a == null || a.horasJornada().compareTo(d.horasJornada()) != 0) {
                cambios.add(nombre + " " + (a == null ? "—" : jornada(a)) + " → " + jornada(d));
            } else if (!a.minutosRefrigerio().equals(d.minutosRefrigerio()) && d.horasJornada().signum() > 0) {
                cambios.add(nombre + " refrigerio " + a.minutosRefrigerio() + " → " + d.minutosRefrigerio() + " min");
            }
        }
        return cambios.isEmpty() ? "sin cambios en los días" : String.join(", ", cambios);
    }

    private static String jornada(DiaHorarioDTO d) {
        return d.horasJornada().signum() == 0 ? "descanso" : d.horasJornada().stripTrailingZeros().toPlainString() + " h";
    }

    private static String efectos(HorarioEmpresaDTO r) {
        int quitados = r.descansosQuitados() == null ? 0 : r.descansosQuitados().size();
        return AuditoriaAsistencia.recalculadas(r.asistenciasRecalculadas() == null ? 0 : r.asistenciasRecalculadas())
                + (quitados == 0 ? "" : quitados == 1 ? ", 1 día libre a cambio quitado"
                : ", " + quitados + " días libres a cambio quitados");
    }

    private HorarioEmpresaDTO ponerAlDia(Long empresaId, Vigencia v, LocalDate hoy) {
        int recalculadas = asistenciaService.recalcularRango(empresaId, v.desde(), v.hasta());
        List<String> quitados = asistenciaService.quitarDescansosQueCaenEnDescanso(
                empresaId, v.desde(), v.minimoEditable());
        return horarioEmpresaService.obtener(empresaId, hoy).conResultado(quitados, recalculadas);
    }
}
