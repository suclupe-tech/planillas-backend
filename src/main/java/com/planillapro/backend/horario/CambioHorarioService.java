package com.planillapro.backend.horario;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.AsistenciaService;
import com.planillapro.backend.cumpleanos.CumpleanosService;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;

/**
 * Guardar el horario y, en la misma transacción, quitar los días libres a cambio que desde hoy caen
 * en un día de descanso. Va aparte porque AsistenciaService ya depende de HorarioEmpresaService.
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
        return guardar(empresaId, request, LocalDate.now(CumpleanosService.ZONA_PERU));
    }

    @Transactional
    HorarioEmpresaDTO guardar(Long empresaId, HorarioEmpresaDTO request, LocalDate hoy) {
        HorarioEmpresaDTO guardado = horarioEmpresaService.guardar(empresaId, request); // valida el acceso
        List<String> quitados = asistenciaService.quitarDescansosQueCaenEnDescanso(empresaId, hoy);
        return guardado.conDescansosQuitados(quitados);
    }
}
