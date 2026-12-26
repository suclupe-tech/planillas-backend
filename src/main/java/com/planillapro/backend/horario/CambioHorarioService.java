package com.planillapro.backend.horario;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.AsistenciaService;
import com.planillapro.backend.horario.HorarioEmpresaService.Vigencia;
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

    public CambioHorarioService(HorarioEmpresaService horarioEmpresaService, AsistenciaService asistenciaService) {
        this.horarioEmpresaService = horarioEmpresaService;
        this.asistenciaService = asistenciaService;
    }

    @Transactional
    public HorarioEmpresaDTO guardar(Long empresaId, HorarioEmpresaDTO request) {
        return guardar(empresaId, request, HorarioEmpresaService.hoy());
    }

    @Transactional
    HorarioEmpresaDTO guardar(Long empresaId, HorarioEmpresaDTO request, LocalDate hoy) {
        Vigencia v = horarioEmpresaService.guardar(empresaId, request, hoy); // valida el acceso
        return ponerAlDia(empresaId, v, hoy);
    }

    @Transactional
    public HorarioEmpresaDTO cancelarProgramado(Long empresaId, LocalDate desde) {
        return cancelarProgramado(empresaId, desde, HorarioEmpresaService.hoy());
    }

    @Transactional
    HorarioEmpresaDTO cancelarProgramado(Long empresaId, LocalDate desde, LocalDate hoy) {
        Vigencia v = horarioEmpresaService.cancelarProgramado(empresaId, desde, hoy); // valida el acceso
        return ponerAlDia(empresaId, v, hoy);
    }

    private HorarioEmpresaDTO ponerAlDia(Long empresaId, Vigencia v, LocalDate hoy) {
        int recalculadas = asistenciaService.recalcularRango(empresaId, v.desde(), v.hasta());
        List<String> quitados = asistenciaService.quitarDescansosQueCaenEnDescanso(
                empresaId, v.desde(), v.minimoEditable());
        return horarioEmpresaService.obtener(empresaId, hoy).conResultado(quitados, recalculadas);
    }
}
