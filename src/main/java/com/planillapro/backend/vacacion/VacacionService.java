package com.planillapro.backend.vacacion;

import com.planillapro.backend.periodo.PlanillasDesactualizadas;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.vacacion.dto.AcumulacionRequestDTO;
import com.planillapro.backend.vacacion.dto.AcumulacionResponseDTO;
import com.planillapro.backend.vacacion.dto.AlertaVacacionesDTO;
import com.planillapro.backend.vacacion.dto.VacacionRequestDTO;
import com.planillapro.backend.vacacion.dto.VacacionResponseDTO;
import com.planillapro.backend.vacacion.dto.VacacionesTrabajadorDTO;

@Service
public class VacacionService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final VacacionRepository vacacionRepository;
    private final AcumulacionVacacionesRepository acumulacionRepository;
    private final TrabajadorRepository trabajadorRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final PlanillasDesactualizadas planillas;

    public VacacionService(
            VacacionRepository vacacionRepository,
            AcumulacionVacacionesRepository acumulacionRepository,
            TrabajadorRepository trabajadorRepository,
            PeriodoPlanillaRepository periodoPlanillaRepository,
            AuthenticatedUserService authenticatedUserService,
            PlanillasDesactualizadas planillas
    ) {
        this.planillas = planillas;
        this.vacacionRepository = vacacionRepository;
        this.acumulacionRepository = acumulacionRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.authenticatedUserService = authenticatedUserService;
    }

    public VacacionesTrabajadorDTO obtener(Long trabajadorId, LocalDate fecha) {
        Trabajador trabajador = buscarTrabajador(trabajadorId);
        LocalDate aFecha = fecha != null ? fecha : LocalDate.now();
        List<Vacacion> vacaciones = vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajadorId);
        List<AcumulacionVacaciones> acumulaciones = acumulacionRepository.findByTrabajadorIdOrderByAnioServicioAsc(trabajadorId);
        List<Integer> anios = acumulaciones.stream().map(AcumulacionVacaciones::getAnioServicio).toList();
        String regimen = trabajador.getEmpresa().getRegimenLaboral();
        Set<Integer> vigentes = SaldoVacaciones.acumulacionesVigentes(
                regimen, trabajador.getFechaIngreso(), vacaciones, anios);

        return new VacacionesTrabajadorDTO(
                trabajadorId,
                aFecha,
                SaldoVacaciones.calcular(regimen, trabajador.getFechaIngreso(), aFecha, vacaciones, anios),
                vacaciones.stream().map(VacacionService::convertir).toList(),
                acumulaciones.stream()
                        .map(a -> convertir(a, trabajador.getFechaIngreso(), vigentes, LocalDate.now()))
                        .toList()
        );
    }

    /** Saldo a una fecha; lo usan también la liquidación y los avisos. */
    public SaldoVacaciones.Resultado saldo(Trabajador trabajador, LocalDate fecha, List<Vacacion> vacaciones) {
        return SaldoVacaciones.calcular(trabajador.getEmpresa().getRegimenLaboral(), trabajador.getFechaIngreso(),
                fecha, vacaciones, acumulacionRepository.aniosDe(trabajador.getId()));
    }

    public List<AlertaVacacionesDTO> alertasEmpresa(Long empresaId) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);
        LocalDate hoy = LocalDate.now();
        List<Vacacion> todas = vacacionRepository.findByEmpresaId(empresaId);
        List<AcumulacionVacaciones> acuerdos = acumulacionRepository.findByEmpresaId(empresaId);

        return trabajadorRepository.findByEmpresaIdAndEstado(empresaId, "ACTIVO").stream()
                .map(t -> {
                    List<Vacacion> propias = todas.stream()
                            .filter(v -> v.getTrabajadorId().equals(t.getId()))
                            .toList();
                    List<Integer> anios = acuerdos.stream()
                            .filter(a -> a.getTrabajadorId().equals(t.getId()))
                            .map(AcumulacionVacaciones::getAnioServicio)
                            .toList();
                    SaldoVacaciones.Resultado s = SaldoVacaciones.calcular(t.getEmpresa().getRegimenLaboral(),
                            t.getFechaIngreso(), hoy, propias, anios);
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
                trabajador.getEmpresa().getRegimenLaboral(), trabajador.getFechaIngreso(), todas, vacacion,
                acumulacionRepository.aniosDe(trabajadorId));
        if (errorFraccion != null) {
            throw new BusinessException(errorFraccion);
        }

        Vacacion guardada = vacacionRepository.save(vacacion);
        planillas.marcar(guardada.getEmpresaId(), trabajadorId, guardada.getFechaInicio(), guardada.getFechaFin(),
                "se registraron vacaciones " + PlanillasDesactualizadas.rango(guardada.getFechaInicio(), guardada.getFechaFin()));
        return convertir(guardada);
    }

    @Transactional
    public void eliminar(Long trabajadorId, Long vacacionId) {
        Trabajador trabajador = buscarTrabajador(trabajadorId);
        Vacacion vacacion = vacacionRepository.findById(vacacionId)
                .filter(v -> v.getTrabajadorId().equals(trabajadorId))
                .orElseThrow(() -> new ResourceNotFoundException("Vacaciones no encontradas"));

        validarSinPlanillaCerrada(trabajador, vacacion.getFechaInicio(), vacacion.getFechaFin());
        vacacionRepository.delete(vacacion);
        planillas.marcar(trabajador.getEmpresa().getId(), trabajadorId, vacacion.getFechaInicio(), vacacion.getFechaFin(),
                "se eliminaron vacaciones " + PlanillasDesactualizadas.rango(vacacion.getFechaInicio(), vacacion.getFechaFin()));
    }

    /**
     * Acuerdo escrito de acumulación (DL 713, art. 18): el descanso del año de servicio se goza junto
     * con el del año siguiente. Se registra antes de que venza el plazo normal de ese año.
     */
    @Transactional
    public AcumulacionResponseDTO registrarAcumulacion(Long trabajadorId, AcumulacionRequestDTO request) {
        Trabajador trabajador = buscarTrabajador(trabajadorId);
        LocalDate ingreso = trabajador.getFechaIngreso();
        if (ingreso == null) {
            throw new BusinessException("El trabajador no tiene fecha de ingreso");
        }
        int anio = request.anioServicio();
        LocalDate limite = SaldoVacaciones.limite(ingreso, anio);

        if (request.fechaAcuerdo().isBefore(ingreso)) {
            throw new BusinessException("El acuerdo no puede ser anterior a la fecha de ingreso");
        }
        if (request.fechaAcuerdo().isAfter(limite)) {
            throw new BusinessException("El acuerdo debe firmarse antes de que venza el plazo del año " + anio
                    + " (" + limite.format(FECHA) + "); después corresponde la indemnización vacacional");
        }
        if (ingreso.plusYears(anio - 1L).isAfter(request.fechaAcuerdo())) {
            throw new BusinessException("El año " + anio + " de servicio aún no empieza en la fecha del acuerdo");
        }
        List<Integer> existentes = acumulacionRepository.aniosDe(trabajadorId);
        if (existentes.contains(anio)) {
            throw new BusinessException("El año " + anio + " ya tiene acuerdo de acumulación");
        }
        if (existentes.contains(anio - 1) || existentes.contains(anio + 1)) {
            throw new BusinessException("Solo se pueden acumular hasta dos descansos seguidos (DL 713, art. 18): "
                    + "el año " + (existentes.contains(anio - 1) ? anio - 1 : anio + 1) + " ya se acumula");
        }
        validarSinPlanillaCerrada(trabajador, limite.plusDays(1), SaldoVacaciones.limite(ingreso, anio + 1).plusDays(1));

        AcumulacionVacaciones a = new AcumulacionVacaciones();
        a.setEmpresaId(trabajador.getEmpresa().getId());
        a.setTrabajadorId(trabajadorId);
        a.setAnioServicio(anio);
        a.setFechaAcuerdo(request.fechaAcuerdo());
        a.setObservacion(request.observacion());
        a = acumulacionRepository.save(a);
        marcarPorAcumulacion(trabajador, anio, "se registró la acumulación de vacaciones del año " + anio);

        List<Integer> anios = new ArrayList<>(existentes);
        anios.add(anio);
        Set<Integer> vigentes = SaldoVacaciones.acumulacionesVigentes(trabajador.getEmpresa().getRegimenLaboral(), ingreso,
                vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajadorId), anios);
        return convertir(a, ingreso, vigentes, LocalDate.now());
    }

    @Transactional
    public void eliminarAcumulacion(Long trabajadorId, Long acumulacionId) {
        Trabajador trabajador = buscarTrabajador(trabajadorId);
        AcumulacionVacaciones a = acumulacionRepository.findById(acumulacionId)
                .filter(x -> x.getTrabajadorId().equals(trabajadorId))
                .orElseThrow(() -> new ResourceNotFoundException("Acuerdo de acumulación no encontrado"));
        LocalDate ingreso = trabajador.getFechaIngreso();
        validarSinPlanillaCerrada(trabajador, SaldoVacaciones.limite(ingreso, a.getAnioServicio()).plusDays(1),
                SaldoVacaciones.limite(ingreso, a.getAnioServicio() + 1).plusDays(1));
        acumulacionRepository.delete(a);
        marcarPorAcumulacion(trabajador, a.getAnioServicio(),
                "se eliminó la acumulación de vacaciones del año " + a.getAnioServicio());
    }

    /**
     * El acuerdo mueve el vencimiento del año: del plazo normal al del año siguiente. Cambia la
     * indemnización vacacional de las mensuales de ese tramo y la liquidación si el cese cae después.
     */
    private void marcarPorAcumulacion(Trabajador trabajador, int anio, String motivo) {
        LocalDate ingreso = trabajador.getFechaIngreso();
        planillas.marcar(trabajador.getEmpresa().getId(), trabajador.getId(),
                SaldoVacaciones.limite(ingreso, anio).plusDays(1),
                SaldoVacaciones.limite(ingreso, anio + 1).plusDays(1), motivo);
    }

    static AcumulacionResponseDTO convertir(
            AcumulacionVacaciones a, LocalDate ingreso, Set<Integer> vigentes, LocalDate hoy) {
        LocalDate limiteNormal = SaldoVacaciones.limite(ingreso, a.getAnioServicio());
        String estado = vigentes.contains(a.getAnioServicio()) ? "VIGENTE"
                : hoy.isAfter(limiteNormal) ? "SIN_EFECTO" : "PENDIENTE";
        return new AcumulacionResponseDTO(a.getId(), a.getAnioServicio(), a.getFechaAcuerdo(), a.getObservacion(),
                limiteNormal, SaldoVacaciones.limite(ingreso, a.getAnioServicio() + 1), estado);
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
