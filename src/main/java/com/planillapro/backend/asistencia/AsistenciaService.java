package com.planillapro.backend.asistencia;

import com.planillapro.backend.asistencia.dto.AsistenciaRequestDTO;
import com.planillapro.backend.asistencia.dto.AsistenciaResponseDTO;
import com.planillapro.backend.horario.HorarioEmpresaService;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Service
public class AsistenciaService {

    private final AsistenciaRepository asistenciaRepository;
    private final TrabajadorRepository trabajadorRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final HorarioEmpresaService horarioEmpresaService;

    public AsistenciaService(
            AsistenciaRepository asistenciaRepository,
            TrabajadorRepository trabajadorRepository,
            AuthenticatedUserService authenticatedUserService,
            HorarioEmpresaService horarioEmpresaService
    ) {
        this.asistenciaRepository = asistenciaRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.authenticatedUserService = authenticatedUserService;
        this.horarioEmpresaService = horarioEmpresaService;
    }

    @Transactional
    public AsistenciaResponseDTO crear(AsistenciaRequestDTO request) {
        Trabajador trabajador = obtenerTrabajadorDeEmpresa(request);

        if (asistenciaRepository.existsByTrabajadorIdAndFecha(
                request.getTrabajadorId(),
                request.getFecha()
        )) {
            throw new BusinessException("Ya existe asistencia registrada para este trabajador en la fecha indicada");
        }

        Asistencia asistencia = new Asistencia();
        asistencia.setEmpresaId(request.getEmpresaId());
        asistencia.setTrabajadorId(request.getTrabajadorId());
        asistencia.setFecha(request.getFecha());
        asistencia.setHoraEntrada(request.getHoraEntrada());
        asistencia.setHoraSalida(request.getHoraSalida());
        asistencia.setEstado(request.getEstado());
        asistencia.setObservacion(request.getObservacion());

        calcularHoras(asistencia);
        aplicarDescansoSustitutorio(asistencia, request.getFechaDescansoSustitutorio());

        Asistencia asistenciaGuardada = asistenciaRepository.save(asistencia);

        return convertirAResponse(asistenciaGuardada, trabajador);
    }

    public List<AsistenciaResponseDTO> listarPorEmpresa(Long empresaId) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        return asistenciaRepository.findByEmpresaIdOrderByFechaDesc(empresaId)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<AsistenciaResponseDTO> listarPorEmpresaYFechas(
            Long empresaId,
            LocalDate fechaDesde,
            LocalDate fechaHasta
    ) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        if (fechaDesde.isAfter(fechaHasta)) {
            throw new BusinessException("La fecha desde no puede ser posterior a la fecha hasta");
        }

        return asistenciaRepository
                .findByEmpresaIdAndFechaBetweenOrderByFechaDesc(empresaId, fechaDesde, fechaHasta)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public AsistenciaResponseDTO buscarPorId(Long id) {
        Asistencia asistencia = obtenerAsistenciaDeEmpresa(id);

        return convertirAResponse(asistencia);
    }

    @Transactional
    public AsistenciaResponseDTO actualizar(Long id, AsistenciaRequestDTO request) {
        Asistencia asistencia = obtenerAsistenciaDeEmpresa(id);

        Trabajador trabajador = obtenerTrabajadorDeEmpresa(request);

        if (asistenciaRepository.existsByTrabajadorIdAndFechaAndIdNot(
                request.getTrabajadorId(),
                request.getFecha(),
                id
        )) {
            throw new BusinessException("Ya existe asistencia registrada para este trabajador en la fecha indicada");
        }

        asistencia.setEmpresaId(request.getEmpresaId());
        asistencia.setTrabajadorId(request.getTrabajadorId());
        asistencia.setFecha(request.getFecha());
        asistencia.setHoraEntrada(request.getHoraEntrada());
        asistencia.setHoraSalida(request.getHoraSalida());
        asistencia.setEstado(request.getEstado());
        asistencia.setObservacion(request.getObservacion());

        calcularHoras(asistencia);
        aplicarDescansoSustitutorio(asistencia, request.getFechaDescansoSustitutorio());

        Asistencia asistenciaActualizada = asistenciaRepository.save(asistencia);

        return convertirAResponse(asistenciaActualizada, trabajador);
    }

    /**
     * Vuelve a calcular las horas de todas las asistencias de la empresa en una fecha, por ejemplo
     * cuando ese día pasa a ser feriado (o deja de serlo). Si ya no hay horas en descanso o feriado,
     * se quita el descanso sustitutorio. Devuelve cuántas asistencias cambiaron.
     * No valida acceso: la llama el servicio de feriados después de validarlo.
     */
    @Transactional
    public int recalcularFecha(Long empresaId, LocalDate fecha) {
        int cambiadas = 0;
        for (Asistencia a : asistenciaRepository.findByEmpresaIdAndFechaBetweenOrderByFechaDesc(empresaId, fecha, fecha)) {
            BigDecimal extraAntes = a.getHorasExtra();
            BigDecimal descansoAntes = a.getHorasDescanso();

            calcularHoras(a);
            if (a.getHorasDescanso() == null || a.getHorasDescanso().signum() == 0) {
                a.setFechaDescansoSustitutorio(null);
            }

            if (distinto(extraAntes, a.getHorasExtra()) || distinto(descansoAntes, a.getHorasDescanso())) {
                asistenciaRepository.save(a);
                cambiadas++;
            }
        }
        return cambiadas;
    }

    private static boolean distinto(BigDecimal antes, BigDecimal despues) {
        BigDecimal a = antes == null ? BigDecimal.ZERO : antes;
        BigDecimal b = despues == null ? BigDecimal.ZERO : despues;
        return a.compareTo(b) != 0;
    }

    @Transactional
    public void eliminar(Long id) {
        Asistencia asistencia = obtenerAsistenciaDeEmpresa(id);

        asistenciaRepository.delete(asistencia);
    }

    private Asistencia obtenerAsistenciaDeEmpresa(Long id) {
        Asistencia asistencia = asistenciaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Asistencia no encontrada"));

        authenticatedUserService.validarAccesoEmpresa(asistencia.getEmpresaId());

        return asistencia;
    }

    private Trabajador obtenerTrabajadorDeEmpresa(AsistenciaRequestDTO request) {
        authenticatedUserService.validarAccesoEmpresa(request.getEmpresaId());

        Trabajador trabajador = trabajadorRepository.findById(request.getTrabajadorId())
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        if (!trabajador.getEmpresa().getId().equals(request.getEmpresaId())) {
            throw new BusinessException("El trabajador no pertenece a la empresa indicada");
        }

        return trabajador;
    }

    /**
     * Día libre que la empresa dio a cambio de trabajar el descanso o un feriado. Solo aplica si ese
     * día hubo horas en descanso o feriado, y no puede ser el mismo día trabajado.
     */
    static void aplicarDescansoSustitutorio(Asistencia asistencia, LocalDate fechaSustitutoria) {
        if (fechaSustitutoria == null) {
            asistencia.setFechaDescansoSustitutorio(null);
            return;
        }
        if (asistencia.getHorasDescanso() == null || asistencia.getHorasDescanso().signum() <= 0) {
            throw new BusinessException(
                    "El descanso sustitutorio solo aplica cuando se trabajó en el día de descanso o en un feriado");
        }
        if (fechaSustitutoria.equals(asistencia.getFecha())) {
            throw new BusinessException("El día libre a cambio debe ser distinto del día trabajado");
        }
        asistencia.setFechaDescansoSustitutorio(fechaSustitutoria);
    }

    private void calcularHoras(Asistencia asistencia) {
        boolean debeCalcularHoras =
                "ASISTIO".equals(asistencia.getEstado()) ||
                "TARDANZA".equals(asistencia.getEstado());

        if (
                asistencia.getHoraEntrada() == null ||
                asistencia.getHoraSalida() == null ||
                !debeCalcularHoras
        ) {
            asistencia.setHorasTrabajadas(BigDecimal.ZERO);
            asistencia.setHorasExtra(BigDecimal.ZERO);
            asistencia.setHorasDescanso(BigDecimal.ZERO);
            return;
        }

        DiaHorarioDTO dia = horarioEmpresaService.diaDe(asistencia.getEmpresaId(), asistencia.getFecha());

        BigDecimal[] horas = calcularHoras(
                asistencia.getHoraEntrada(), asistencia.getHoraSalida(), dia);
        asistencia.setHorasTrabajadas(horas[0]);
        asistencia.setHorasExtra(horas[1]);
        asistencia.setHorasDescanso(horas[2]);
    }

    /**
     * Horas de un día según el horario de la empresa: {trabajadas, extra, en día de descanso}.
     * Se descuenta el refrigerio de ese día y lo que pase de su jornada es extra.
     * En un día de descanso (jornada 0) lo trabajado no es sobretiempo sino trabajo en día
     * de descanso, que se paga aparte con sobretasa del 100 % (D.Leg. 713, art. 3).
     */
    static BigDecimal[] calcularHoras(LocalTime entrada, LocalTime salida, DiaHorarioDTO dia) {
        long minutosTrabajados = Duration.between(entrada, salida).toMinutes() - dia.minutosRefrigerio();

        if (minutosTrabajados < 0) {
            minutosTrabajados = 0;
        }

        BigDecimal horasTrabajadas = BigDecimal.valueOf(minutosTrabajados)
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);

        BigDecimal cero = BigDecimal.ZERO.setScale(2);

        if (dia.horasJornada().signum() == 0) {
            return new BigDecimal[]{horasTrabajadas, cero, horasTrabajadas};
        }

        BigDecimal horasExtra = horasTrabajadas.compareTo(dia.horasJornada()) > 0
                ? horasTrabajadas.subtract(dia.horasJornada())
                : BigDecimal.ZERO;

        return new BigDecimal[]{horasTrabajadas, horasExtra.setScale(2, RoundingMode.HALF_UP), cero};
    }

    private AsistenciaResponseDTO convertirAResponse(Asistencia asistencia) {
        Trabajador trabajador = trabajadorRepository.findById(asistencia.getTrabajadorId())
                .orElse(null);

        return convertirAResponse(asistencia, trabajador);
    }

    private AsistenciaResponseDTO convertirAResponse(
            Asistencia asistencia,
            Trabajador trabajador
    ) {
        AsistenciaResponseDTO response = new AsistenciaResponseDTO();

        response.setId(asistencia.getId());
        response.setEmpresaId(asistencia.getEmpresaId());
        response.setTrabajadorId(asistencia.getTrabajadorId());

        if (trabajador != null) {
            response.setTrabajadorNombre(
                    trabajador.getNombres() + " " + trabajador.getApellidos()
            );
        } else {
            response.setTrabajadorNombre("Trabajador no encontrado");
        }

        response.setFecha(asistencia.getFecha());
        response.setHoraEntrada(asistencia.getHoraEntrada());
        response.setHoraSalida(asistencia.getHoraSalida());
        response.setHorasTrabajadas(asistencia.getHorasTrabajadas());
        response.setHorasExtra(asistencia.getHorasExtra());
        response.setHorasDescanso(asistencia.getHorasDescanso());
        response.setFechaDescansoSustitutorio(asistencia.getFechaDescansoSustitutorio());
        response.setEstado(asistencia.getEstado());
        response.setObservacion(asistencia.getObservacion());

        return response;
    }
}