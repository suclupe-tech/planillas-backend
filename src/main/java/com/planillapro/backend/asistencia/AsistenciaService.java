package com.planillapro.backend.asistencia;

import com.planillapro.backend.periodo.PlanillasDesactualizadas;
import com.planillapro.backend.asistencia.dto.AsistenciaRequestDTO;
import com.planillapro.backend.asistencia.dto.AsistenciaResponseDTO;
import com.planillapro.backend.horario.ExcepcionDescanso;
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
    private final AuditoriaAsistencia auditoria;
    private final PlanillasDesactualizadas planillas;
    private final ExcepcionDescanso excepcionDescanso;

    public AsistenciaService(
            AsistenciaRepository asistenciaRepository,
            TrabajadorRepository trabajadorRepository,
            AuthenticatedUserService authenticatedUserService,
            HorarioEmpresaService horarioEmpresaService,
            AuditoriaAsistencia auditoria,
            ExcepcionDescanso excepcionDescanso,
            PlanillasDesactualizadas planillas
    ) {
        this.planillas = planillas;
        this.excepcionDescanso = excepcionDescanso;
        this.asistenciaRepository = asistenciaRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.authenticatedUserService = authenticatedUserService;
        this.horarioEmpresaService = horarioEmpresaService;
        this.auditoria = auditoria;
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
        validarQueNoEsSuDiaLibre(asistencia);
        aplicarDescansoSustitutorio(asistencia, request.getFechaDescansoSustitutorio());

        Asistencia asistenciaGuardada = asistenciaRepository.save(asistencia);
        auditoria.creada(asistenciaGuardada);
        planillas.marcar(asistenciaGuardada.getEmpresaId(), asistenciaGuardada.getTrabajadorId(),
                asistenciaGuardada.getFecha(), "se registró una asistencia del "
                        + PlanillasDesactualizadas.fecha(asistenciaGuardada.getFecha()));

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
        AuditoriaAsistencia.Foto antes = AuditoriaAsistencia.Foto.de(asistencia);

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
        validarQueNoEsSuDiaLibre(asistencia);
        aplicarDescansoSustitutorio(asistencia, request.getFechaDescansoSustitutorio());

        Asistencia asistenciaActualizada = asistenciaRepository.save(asistencia);
        auditoria.editada(antes, asistenciaActualizada);
        if (!antes.equals(AuditoriaAsistencia.Foto.de(asistenciaActualizada))) {
            marcarEdicion(antes, asistenciaActualizada);
        }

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
        int cambiadas = recalcularRango(empresaId, fecha, fecha);
        // Si la fecha pasó a ser feriado, ya no sirve como día libre a cambio: ese día descansaba igual.
        // Se quita y el trabajo compensado vuelve a pagarse con la sobretasa del 100 %.
        if (horarioEmpresaService.diaDe(empresaId, fecha).horasJornada().signum() == 0) {
            for (Asistencia a : asistenciaRepository.findByEmpresaIdAndFechaDescansoSustitutorio(empresaId, fecha)) {
                a.setFechaDescansoSustitutorio(null);
                asistenciaRepository.save(a);
                cambiadas++;
            }
        }
        return cambiadas;
    }

    /**
     * Vuelve a calcular las horas de las asistencias de la empresa entre dos fechas (sin {@code hasta}: de
     * {@code desde} en adelante), por ejemplo cuando cambia el horario que rige en esas fechas. Devuelve
     * cuántas cambiaron. No valida acceso: lo llama quien ya lo validó.
     */
    @Transactional
    public int recalcularRango(Long empresaId, LocalDate desde, LocalDate hasta) {
        LocalDate fin = hasta != null ? hasta : FECHA_MAXIMA;
        int cambiadas = 0;
        for (Asistencia a : asistenciaRepository.findByEmpresaIdAndFechaBetweenOrderByFechaDesc(empresaId, desde, fin)) {
            BigDecimal extraAntes = a.getHorasExtra();
            BigDecimal descansoAntes = a.getHorasDescanso();
            LocalDate libreAntes = a.getFechaDescansoSustitutorio();

            calcularHoras(a);
            if (a.getHorasDescanso() == null || a.getHorasDescanso().signum() == 0) {
                a.setFechaDescansoSustitutorio(null);
            }

            if (distinto(extraAntes, a.getHorasExtra()) || distinto(descansoAntes, a.getHorasDescanso())
                    || !java.util.Objects.equals(libreAntes, a.getFechaDescansoSustitutorio())) {
                asistenciaRepository.save(a);
                cambiadas++;
            }
        }
        return cambiadas;
    }

    private static final LocalDate FECHA_MAXIMA = LocalDate.of(2999, 12, 31);

    /**
     * Después de cambiar el horario: un día libre a cambio que ahora cae en un día de descanso ya no
     * compensa nada (ese día no se trabajaba igual). Se quita y el día trabajado vuelve a pagarse con
     * la sobretasa del 100 %. Solo mira días libres desde {@code desde} (cuando empieza a regir el cambio) y no
     * toca días trabajados antes de {@code minimoEditable}: esos ya se pagaron en una planilla cerrada.
     * No valida acceso: lo llama el cambio de horario.
     *
     * @return una línea por cada día libre quitado, para avisar a quien cambió el horario
     */
    @Transactional
    public List<String> quitarDescansosQueCaenEnDescanso(Long empresaId, LocalDate desde, LocalDate minimoEditable) {
        List<String> quitados = new java.util.ArrayList<>();
        for (Asistencia a : asistenciaRepository
                .findByEmpresaIdAndFechaDescansoSustitutorioGreaterThanEqualOrderByFechaDescansoSustitutorio(empresaId, desde)) {
            LocalDate libre = a.getFechaDescansoSustitutorio();
            if (a.getFecha().isBefore(minimoEditable)
                    || horarioEmpresaService.diaDe(empresaId, libre).horasJornada().signum() > 0) {
                continue;
            }
            String nombre = trabajadorRepository.findById(a.getTrabajadorId())
                    .map(t -> t.getNombres() + " " + t.getApellidos())
                    .orElse("Trabajador " + a.getTrabajadorId());
            quitados.add(nombre + ": el " + ddmm(libre) + " ya no es día laborable; el " + ddmm(a.getFecha())
                    + " trabajado vuelve a pagarse con sobretasa del 100 %");
            a.setFechaDescansoSustitutorio(null);
            asistenciaRepository.save(a);
        }
        return quitados;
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
        auditoria.eliminada(AuditoriaAsistencia.Foto.de(asistencia), asistencia.getEmpresaId());
        planillas.marcar(asistencia.getEmpresaId(), asistencia.getTrabajadorId(), asistencia.getFecha(),
                "se eliminó una asistencia del " + PlanillasDesactualizadas.fecha(asistencia.getFecha()));
    }

    /** La planilla de la fecha anterior y la de la nueva (si se movió de día, o de trabajador). */
    private void marcarEdicion(AuditoriaAsistencia.Foto antes, Asistencia a) {
        String motivo = "se editó una asistencia del " + PlanillasDesactualizadas.fecha(a.getFecha());
        planillas.marcar(a.getEmpresaId(), a.getTrabajadorId(), a.getFecha(), motivo);
        if (!antes.fecha().equals(a.getFecha()) || !antes.trabajadorId().equals(a.getTrabajadorId())) {
            planillas.marcar(a.getEmpresaId(), antes.trabajadorId(), antes.fecha(), motivo);
        }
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

    /** Máximo entre el feriado trabajado y su día libre: la ley no fija plazo, esto solo evita errores de fecha. */
    static final int DIAS_MAXIMOS_FERIADO = 90;

    /**
     * Día libre que la empresa dio a cambio de trabajar el descanso semanal o un feriado. Si es válido,
     * ese día no lleva la sobretasa del 100 % (D.Leg. 713, arts. 3 y 9).
     */
    void aplicarDescansoSustitutorio(Asistencia asistencia, LocalDate fechaSustitutoria) {
        if (fechaSustitutoria == null) {
            asistencia.setFechaDescansoSustitutorio(null);
            return;
        }
        Long empresaId = asistencia.getEmpresaId();
        validarFechaSustitutoria(asistencia, fechaSustitutoria,
                horarioEmpresaService.esDescansoSemanal(empresaId, asistencia.getFecha()),
                horarioEmpresaService.diaDe(empresaId, fechaSustitutoria).horasJornada().signum() > 0);

        asistenciaRepository.findByTrabajadorIdAndFecha(asistencia.getTrabajadorId(), fechaSustitutoria)
                .filter(otra -> otra.getHorasTrabajadas() != null && otra.getHorasTrabajadas().signum() > 0)
                .ifPresent(otra -> {
                    throw new BusinessException("El " + ddmm(fechaSustitutoria)
                            + " el trabajador tiene horas trabajadas registradas: no fue un día libre");
                });
        boolean yaUsado = asistenciaRepository
                .findByTrabajadorIdAndFechaDescansoSustitutorio(asistencia.getTrabajadorId(), fechaSustitutoria)
                .stream()
                .anyMatch(otra -> !otra.getId().equals(asistencia.getId()));
        if (yaUsado) {
            throw new BusinessException("El " + ddmm(fechaSustitutoria)
                    + " ya es el día libre a cambio de otro día trabajado: un día libre compensa un solo día");
        }
        asistencia.setFechaDescansoSustitutorio(fechaSustitutoria);
    }

    /**
     * Reglas que dependen solo de las fechas.
     * <ul>
     *   <li>Descanso semanal trabajado: el día libre va en la misma semana, de lunes a domingo (art. 3).
     *       Si el día también era feriado se aplica esta regla, la más estricta.</li>
     *   <li>Feriado trabajado: la ley no fija plazo (art. 9); se limita a {@value #DIAS_MAXIMOS_FERIADO} días.</li>
     *   <li>El día libre tiene que ser laborable: dar libre un domingo de descanso o un feriado no compensa nada.</li>
     * </ul>
     */
    static void validarFechaSustitutoria(Asistencia asistencia, LocalDate sustituto,
                                         boolean trabajoEnDescansoSemanal, boolean sustitutoLaborable) {
        if (asistencia.getHorasDescanso() == null || asistencia.getHorasDescanso().signum() <= 0) {
            throw new BusinessException(
                    "El descanso sustitutorio solo aplica cuando se trabajó en el día de descanso o en un feriado");
        }
        LocalDate trabajado = asistencia.getFecha();
        if (sustituto.equals(trabajado)) {
            throw new BusinessException("El día libre a cambio debe ser distinto del día trabajado");
        }
        if (trabajoEnDescansoSemanal) {
            LocalDate lunes = trabajado.with(java.time.DayOfWeek.MONDAY);
            LocalDate domingo = trabajado.with(java.time.DayOfWeek.SUNDAY);
            if (sustituto.isBefore(lunes) || sustituto.isAfter(domingo)) {
                throw new BusinessException("Por trabajar su día de descanso semanal, el día libre debe darse en la misma "
                        + "semana (del lunes " + ddmm(lunes) + " al domingo " + ddmm(domingo) + "). Si no, corresponde "
                        + "pagar ese día con sobretasa del 100 % (D.Leg. 713, art. 3)");
            }
        } else if (Math.abs(sustituto.toEpochDay() - trabajado.toEpochDay()) > DIAS_MAXIMOS_FERIADO) {
            throw new BusinessException("El día libre a cambio del feriado debe estar a no más de "
                    + DIAS_MAXIMOS_FERIADO + " días del día trabajado");
        }
        if (!sustitutoLaborable) {
            throw new BusinessException("El " + ddmm(sustituto) + " ya es día de descanso o feriado: "
                    + "el día libre a cambio tiene que ser un día laborable");
        }
    }

    /** Si este día es el día libre a cambio de otro, no puede tener horas trabajadas. */
    private void validarQueNoEsSuDiaLibre(Asistencia asistencia) {
        if (asistencia.getHorasTrabajadas() == null || asistencia.getHorasTrabajadas().signum() <= 0) {
            return;
        }
        asistenciaRepository.findByTrabajadorIdAndFechaDescansoSustitutorio(
                        asistencia.getTrabajadorId(), asistencia.getFecha())
                .stream()
                .filter(otra -> !otra.getId().equals(asistencia.getId()))
                .findFirst()
                .ifPresent(otra -> {
                    throw new BusinessException("El " + ddmm(asistencia.getFecha()) + " es el día libre a cambio del "
                            + ddmm(otra.getFecha()) + " trabajado. Quita ese descanso sustitutorio antes de registrar horas");
                });
    }

    private static String ddmm(LocalDate fecha) {
        return String.format("%02d/%02d/%d", fecha.getDayOfMonth(), fecha.getMonthValue(), fecha.getYear());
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
        response.setFueraJornadaMaxima(trabajador != null && trabajador.getExclusionJornada() != null);
        response.setDescansoExceptuado(asistencia.getHorasDescanso() != null && asistencia.getHorasDescanso().signum() > 0
                && excepcionDescanso.sinRecargo(trabajador, asistencia.getEmpresaId(), asistencia.getFecha()));
        response.setEstado(asistencia.getEstado());
        response.setObservacion(asistencia.getObservacion());

        return response;
    }
}