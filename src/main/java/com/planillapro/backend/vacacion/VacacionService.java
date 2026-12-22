package com.planillapro.backend.vacacion;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.vacacion.dto.AlertaVacacionesDTO;
import com.planillapro.backend.vacacion.dto.VacacionRequestDTO;
import com.planillapro.backend.vacacion.dto.VacacionResponseDTO;
import com.planillapro.backend.vacacion.dto.VacacionesTrabajadorDTO;

@Service
public class VacacionService {

    private final VacacionRepository vacacionRepository;
    private final TrabajadorRepository trabajadorRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final AuthenticatedUserService authenticatedUserService;

    public VacacionService(
            VacacionRepository vacacionRepository,
            TrabajadorRepository trabajadorRepository,
            PeriodoPlanillaRepository periodoPlanillaRepository,
            AuthenticatedUserService authenticatedUserService
    ) {
        this.vacacionRepository = vacacionRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.authenticatedUserService = authenticatedUserService;
    }

    public VacacionesTrabajadorDTO obtener(Long trabajadorId, LocalDate fecha) {
        Trabajador trabajador = buscarTrabajador(trabajadorId);
        LocalDate aFecha = fecha != null ? fecha : LocalDate.now();
        List<Vacacion> vacaciones = vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajadorId);

        return new VacacionesTrabajadorDTO(
                trabajadorId,
                aFecha,
                saldo(trabajador, aFecha, vacaciones),
                vacaciones.stream().map(VacacionService::convertir).toList()
        );
    }

    /** Saldo a una fecha; lo usan también la liquidación y los avisos. */
    public SaldoVacaciones.Resultado saldo(Trabajador trabajador, LocalDate fecha, List<Vacacion> vacaciones) {
        return SaldoVacaciones.calcular(
                trabajador.getEmpresa().getRegimenLaboral(), trabajador.getFechaIngreso(), fecha, vacaciones);
    }

    public List<AlertaVacacionesDTO> alertasEmpresa(Long empresaId) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);
        LocalDate hoy = LocalDate.now();
        List<Vacacion> todas = vacacionRepository.findByEmpresaId(empresaId);

        return trabajadorRepository.findByEmpresaIdAndEstado(empresaId, "ACTIVO").stream()
                .map(t -> {
                    List<Vacacion> propias = todas.stream()
                            .filter(v -> v.getTrabajadorId().equals(t.getId()))
                            .toList();
                    SaldoVacaciones.Resultado s = saldo(t, hoy, propias);
                    return new AlertaVacacionesDTO(t.getId(), s.pendientes(), s.vencidos(), s.proximoVencimiento());
                })
                .toList();
    }

    @Transactional
    public VacacionResponseDTO registrar(Long trabajadorId, VacacionRequestDTO request) {
        Trabajador trabajador = buscarTrabajador(trabajadorId);

        if (!"ACTIVO".equals(trabajador.getEstado())) {
            throw new BusinessException("Solo se registran vacaciones de trabajadores activos");
        }
        if (request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new BusinessException("La fecha de fin no puede ser anterior a la de inicio");
        }
        if (trabajador.getFechaIngreso() != null && request.getFechaInicio().isBefore(trabajador.getFechaIngreso())) {
            throw new BusinessException("Las vacaciones no pueden empezar antes de la fecha de ingreso");
        }
        if (!vacacionRepository.findByTrabajadorIdAndFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(
                trabajadorId, request.getFechaFin(), request.getFechaInicio()).isEmpty()) {
            throw new BusinessException("Ya hay vacaciones registradas en esas fechas");
        }
        validarSinPlanillaCerrada(trabajador, request.getFechaInicio(), request.getFechaFin());

        Vacacion vacacion = new Vacacion();
        vacacion.setEmpresaId(trabajador.getEmpresa().getId());
        vacacion.setTrabajadorId(trabajadorId);
        vacacion.setFechaInicio(request.getFechaInicio());
        vacacion.setFechaFin(request.getFechaFin());
        vacacion.setDias((int) ChronoUnit.DAYS.between(request.getFechaInicio(), request.getFechaFin()) + 1);
        vacacion.setObservacion(request.getObservacion());

        List<Vacacion> todas = new ArrayList<>(vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajadorId));
        todas.add(vacacion);
        String errorFraccion = SaldoVacaciones.validarFraccionamiento(
                trabajador.getEmpresa().getRegimenLaboral(), trabajador.getFechaIngreso(), todas, vacacion);
        if (errorFraccion != null) {
            throw new BusinessException(errorFraccion);
        }

        return convertir(vacacionRepository.save(vacacion));
    }

    @Transactional
    public void eliminar(Long trabajadorId, Long vacacionId) {
        Trabajador trabajador = buscarTrabajador(trabajadorId);
        Vacacion vacacion = vacacionRepository.findById(vacacionId)
                .filter(v -> v.getTrabajadorId().equals(trabajadorId))
                .orElseThrow(() -> new ResourceNotFoundException("Vacaciones no encontradas"));

        validarSinPlanillaCerrada(trabajador, vacacion.getFechaInicio(), vacacion.getFechaFin());
        vacacionRepository.delete(vacacion);
    }

    /** Si la planilla de esos días ya se cerró, cambiar las vacaciones la dejaría desalineada. */
    private void validarSinPlanillaCerrada(Trabajador trabajador, LocalDate inicio, LocalDate fin) {
        boolean cerrada = periodoPlanillaRepository.findByEmpresaId(trabajador.getEmpresa().getId()).stream()
                .filter(p -> "MENSUAL".equalsIgnoreCase(p.getTipo()))
                .filter(p -> "CERRADO".equals(p.getEstado()))
                .anyMatch(p -> !p.getFechaInicio().isAfter(fin) && !p.getFechaFin().isBefore(inicio));
        if (cerrada) {
            throw new BusinessException("La planilla mensual de esas fechas ya está cerrada");
        }
    }

    private Trabajador buscarTrabajador(Long trabajadorId) {
        Trabajador trabajador = trabajadorRepository.findById(trabajadorId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));
        authenticatedUserService.validarAccesoEmpresa(trabajador.getEmpresa().getId());
        return trabajador;
    }

    private static VacacionResponseDTO convertir(Vacacion v) {
        return new VacacionResponseDTO(v.getId(), v.getFechaInicio(), v.getFechaFin(), v.getDias(), v.getObservacion());
    }
}
