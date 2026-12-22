package com.planillapro.backend.horario;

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
    private final AuthenticatedUserService authenticatedUserService;

    public FeriadoService(FeriadoRepository repository, AuthenticatedUserService authenticatedUserService) {
        this.repository = repository;
        this.authenticatedUserService = authenticatedUserService;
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
        return aDto(repository.save(f));
    }

    @Transactional
    public void eliminar(Long empresaId, Long feriadoId) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        Feriado f = repository.findById(feriadoId)
                .filter(x -> x.getEmpresaId() == null || x.getEmpresaId().equals(empresaId))
                .orElseThrow(() -> new BusinessException("El feriado no existe"));

        if (f.getEmpresaId() == null) {
            throw new BusinessException("Los feriados nacionales no se pueden eliminar");
        }
        repository.delete(f);
    }

    private static FeriadoDTO aDto(Feriado f) {
        return new FeriadoDTO(f.getId(), f.getFecha(), f.getNombre(), f.getEmpresaId() == null);
    }
}
