package com.planillapro.backend.horario;

import com.planillapro.backend.periodo.PlanillasDesactualizadas;
import com.planillapro.backend.asistencia.AsistenciaService;
import com.planillapro.backend.asistencia.AuditoriaAsistencia;
import com.planillapro.backend.horario.dto.FeriadoDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Calendario de feriados: los nacionales vienen cargados; cada empresa agrega los suyos
 * (feriados regionales o locales). Un feriado cuenta como día de descanso en asistencia.
 */
@Service
public class FeriadoService {

    private final FeriadoRepository repository;
    private final AsistenciaService asistenciaService;
    private final AuthenticatedUserService authenticatedUserService;
    private final AuditoriaAsistencia auditoria;
    private final PlanillasDesactualizadas planillas;

    public FeriadoService(FeriadoRepository repository, AsistenciaService asistenciaService,
                          AuthenticatedUserService authenticatedUserService, AuditoriaAsistencia auditoria,
                          PlanillasDesactualizadas planillas) {
        this.planillas = planillas;
        this.repository = repository;
        this.asistenciaService = asistenciaService;
        this.authenticatedUserService = authenticatedUserService;
        this.auditoria = auditoria;
    }

    public List<FeriadoDTO> listar(Long empresaId, int anio) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);
        return repository.deEmpresaEntre(empresaId, LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31))
                .stream()
                .map(FeriadoService::aDto)
                .toList();
    }

    @Transactional
    public FeriadoDTO crear(Long empresaId, FeriadoDTO request) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        if (repository.esFeriado(empresaId, request.fecha())) {
            throw new BusinessException("Esa fecha ya es feriado");
        }

        Feriado f = new Feriado();
        f.setEmpresaId(empresaId);
        f.setFecha(request.fecha());
        f.setNombre(request.nombre().trim());
        Feriado guardado = repository.saveAndFlush(f);

        // Las asistencias ya registradas ese día pasan a contarse como trabajo en feriado.
        int recalculadas = asistenciaService.recalcularFecha(empresaId, guardado.getFecha());
        auditoria.deEmpresa(empresaId, "AGREGAR_FERIADO", AuditoriaAsistencia.fecha(guardado.getFecha()) + " "
                + guardado.getNombre() + " · " + AuditoriaAsistencia.recalculadas(recalculadas));
        planillas.marcar(empresaId, null, guardado.getFecha(),
                "se agregó el feriado del " + PlanillasDesactualizadas.fecha(guardado.getFecha()));
        return new FeriadoDTO(guardado.getId(), guardado.getFecha(), guardado.getNombre(), false, recalculadas);
    }

    /** Devuelve cuántas asistencias de esa fecha volvieron a calcularse como día normal. */
    @Transactional
    public int eliminar(Long empresaId, Long feriadoId) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        Feriado f = repository.findById(feriadoId)
                .filter(x -> x.getEmpresaId() == null || x.getEmpresaId().equals(empresaId))
                .orElseThrow(() -> new BusinessException("El feriado no existe"));

        if (f.getEmpresaId() == null) {
            throw new BusinessException("Los feriados nacionales no se pueden eliminar");
        }
        repository.delete(f);
        repository.flush();
        int recalculadas = asistenciaService.recalcularFecha(empresaId, f.getFecha());
        auditoria.deEmpresa(empresaId, "QUITAR_FERIADO", AuditoriaAsistencia.fecha(f.getFecha()) + " "
                + f.getNombre() + " · " + AuditoriaAsistencia.recalculadas(recalculadas));
        planillas.marcar(empresaId, null, f.getFecha(),
                "se quitó el feriado del " + PlanillasDesactualizadas.fecha(f.getFecha()));
        return recalculadas;
    }

    private static FeriadoDTO aDto(Feriado f) {
        return new FeriadoDTO(f.getId(), f.getFecha(), f.getNombre(), f.getEmpresaId() == null);
    }
}
