package com.planillapro.backend.horario;

import com.planillapro.backend.cumpleanos.CumpleanosService;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import com.planillapro.backend.horario.dto.VersionHorarioDTO;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Horario semanal de la empresa: cuántas horas de jornada y cuántos minutos de refrigerio
 * corresponden a cada día. Lo usa el cálculo de horas extra de asistencia.
 *
 * <p>Tiene historial: cada cambio es una versión que rige desde una fecha, y cada fecha se calcula con la
 * versión vigente ese día. Un cambio no puede regir dentro de una planilla ya cerrada.
 */
@Service
public class HorarioEmpresaService {

    /** Jornada máxima semanal (Constitución art. 25 y D.S. 007-2002-TR). */
    public static final BigDecimal MAXIMO_SEMANAL = new BigDecimal("48");

    /** Fecha con la que se guarda una versión que rige "desde el inicio". */
    public static final LocalDate INICIO = LocalDate.of(2000, 1, 1);

    /** Hasta cuánto se puede programar un cambio por adelantado. */
    static final int MESES_MAXIMOS_PROGRAMADO = 12;

    private static final BigDecimal JORNADA_DEFECTO = new BigDecimal("8");
    private static final int REFRIGERIO_DEFECTO = 60;
    private static final DateTimeFormatter DDMMYYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final HorarioEmpresaRepository repository;
    private final FeriadoRepository feriadoRepository;
    private final PeriodoPlanillaRepository periodoRepository;
    private final AuthenticatedUserService authenticatedUserService;

    public HorarioEmpresaService(HorarioEmpresaRepository repository,
                                 FeriadoRepository feriadoRepository,
                                 PeriodoPlanillaRepository periodoRepository,
                                 AuthenticatedUserService authenticatedUserService) {
        this.repository = repository;
        this.feriadoRepository = feriadoRepository;
        this.periodoRepository = periodoRepository;
        this.authenticatedUserService = authenticatedUserService;
    }

    /**
     * Versión recién guardada o quitada: qué fechas cubre (para recalcular solo esas asistencias) y qué
     * horario regía en {@code desde} antes y después del cambio (para la auditoría).
     */
    public record Vigencia(LocalDate desde, LocalDate hasta, LocalDate minimoEditable,
                           List<DiaHorarioDTO> antes, List<DiaHorarioDTO> despues) {
    }

    /** Horario por defecto: lunes a sábado 8 h con 60 min de refrigerio, domingo descanso. */
    public static DiaHorarioDTO diaPorDefecto(int diaSemana) {
        return diaSemana == DayOfWeek.SUNDAY.getValue()
                ? new DiaHorarioDTO(diaSemana, BigDecimal.ZERO, 0)
                : new DiaHorarioDTO(diaSemana, JORNADA_DEFECTO, REFRIGERIO_DEFECTO);
    }

    public HorarioEmpresaDTO obtener(Long empresaId) {
        return obtener(empresaId, hoy());
    }

    HorarioEmpresaDTO obtener(Long empresaId, LocalDate hoy) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        TreeMap<LocalDate, List<DiaHorarioDTO>> guardadas = versiones(empresaId);
        LocalDate minimo = minimoEditable(empresaId);

        Map.Entry<LocalDate, List<DiaHorarioDTO>> vigente = guardadas.floorEntry(hoy);
        List<DiaHorarioDTO> dias = vigente == null ? diasPorDefecto() : vigente.getValue();
        LocalDate desde = vigente == null || vigente.getKey().equals(INICIO) ? null : vigente.getKey();

        List<VersionHorarioDTO> historial = new ArrayList<>();
        if (!guardadas.isEmpty() && guardadas.firstKey().isAfter(INICIO)) {
            // Antes de la primera versión guardada regía el horario por defecto.
            historial.add(version(null, guardadas.firstKey().minusDays(1), hoy, true, diasPorDefecto()));
        }
        for (Map.Entry<LocalDate, List<DiaHorarioDTO>> v : guardadas.entrySet()) {
            LocalDate siguiente = guardadas.higherKey(v.getKey());
            historial.add(version(v.getKey().equals(INICIO) ? null : v.getKey(),
                    siguiente == null ? null : siguiente.minusDays(1), hoy, false, v.getValue()));
        }

        BigDecimal total = total(dias);
        return new HorarioEmpresaDTO(dias, total, !guardadas.isEmpty(), advertencia(total), List.of(),
                desde, minimo.equals(INICIO) ? null : minimo, historial, null, hoy);
    }

    /**
     * Guarda una versión del horario que rige desde {@code request.vigenteDesde()} (sin fecha: desde hoy, o desde
     * lo más antiguo posible si es el primer horario de la empresa). Si ya había una versión desde esa misma fecha,
     * la reemplaza. Las asistencias de las fechas que cubre las recalcula quien llama (ver CambioHorarioService).
     */
    @Transactional
    public Vigencia guardar(Long empresaId, HorarioEmpresaDTO request, LocalDate hoy) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        Set<Integer> vistos = new HashSet<>();
        for (DiaHorarioDTO dia : request.dias()) {
            if (!vistos.add(dia.diaSemana())) {
                throw new BusinessException("El horario tiene días repetidos");
            }
        }

        TreeMap<LocalDate, List<DiaHorarioDTO>> guardadas = versiones(empresaId);
        LocalDate minimo = minimoEditable(empresaId);
        LocalDate desde = request.vigenteDesde() != null ? request.vigenteDesde()
                : guardadas.isEmpty() ? minimo : hoy;

        if (desde.isBefore(minimo)) {
            throw new BusinessException("Hay una planilla cerrada hasta el " + ddmm(minimo.minusDays(1))
                    + ": sus horas ya se pagaron con el horario de entonces. El cambio puede regir desde el "
                    + ddmm(minimo) + ".");
        }
        if (desde.isAfter(hoy.plusMonths(MESES_MAXIMOS_PROGRAMADO))) {
            throw new BusinessException("Un cambio de horario se puede programar hasta con "
                    + MESES_MAXIMOS_PROGRAMADO + " meses de anticipación");
        }

        Map.Entry<LocalDate, List<DiaHorarioDTO>> previa = guardadas.floorEntry(desde);
        List<DiaHorarioDTO> antes = previa == null ? diasPorDefecto() : previa.getValue();

        repository.deleteByEmpresaIdAndVigenteDesde(empresaId, desde);
        repository.flush();

        for (DiaHorarioDTO dia : request.dias()) {
            HorarioEmpresa h = new HorarioEmpresa();
            h.setEmpresaId(empresaId);
            h.setVigenteDesde(desde);
            h.setDiaSemana(dia.diaSemana().shortValue());
            h.setHorasJornada(dia.horasJornada());
            h.setMinutosRefrigerio(dia.minutosRefrigerio());
            repository.save(h);
        }
        repository.flush();

        LocalDate siguiente = guardadas.higherKey(desde);
        List<DiaHorarioDTO> despues = request.dias().stream()
                .sorted((a, b) -> a.diaSemana() - b.diaSemana()).toList();
        return new Vigencia(desde, siguiente == null ? null : siguiente.minusDays(1), minimo, antes, despues);
    }

    /**
     * Cancela un cambio programado (que todavía no empieza). Esas fechas vuelven a regirse por la versión
     * anterior. Los cambios que ya empezaron no se borran: se corrigen guardando otra versión.
     */
    @Transactional
    public Vigencia cancelarProgramado(Long empresaId, LocalDate desde, LocalDate hoy) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        if (!repository.existsByEmpresaIdAndVigenteDesde(empresaId, desde)) {
            throw new ResourceNotFoundException("No hay un cambio de horario desde el " + ddmm(desde));
        }
        if (!desde.isAfter(hoy)) {
            throw new BusinessException("Ese horario ya está en uso desde el " + ddmm(desde)
                    + ": para corregirlo, guarde un horario nuevo");
        }
        TreeMap<LocalDate, List<DiaHorarioDTO>> guardadas = versiones(empresaId);
        LocalDate siguiente = guardadas.higherKey(desde);
        Map.Entry<LocalDate, List<DiaHorarioDTO>> previa = guardadas.lowerEntry(desde);
        List<DiaHorarioDTO> antes = guardadas.get(desde);
        repository.deleteByEmpresaIdAndVigenteDesde(empresaId, desde);
        repository.flush();
        return new Vigencia(desde, siguiente == null ? null : siguiente.minusDays(1), minimoEditable(empresaId),
                antes, previa == null ? diasPorDefecto() : previa.getValue());
    }

    /**
     * Jornada y refrigerio que aplican a una fecha, según la versión del horario vigente ese día. Un feriado
     * (nacional o de la empresa) tiene jornada 0: lo trabajado ese día se paga como trabajo en descanso o
     * feriado, al 100 %. No valida acceso: lo usa el cálculo interno.
     */
    public DiaHorarioDTO diaDe(Long empresaId, LocalDate fecha) {
        DiaHorarioDTO horario = horarioDelDia(empresaId, fecha);

        if (feriadoRepository.esFeriado(empresaId, fecha)) {
            return new DiaHorarioDTO(horario.diaSemana(), BigDecimal.ZERO, horario.minutosRefrigerio());
        }
        return horario;
    }

    /** Si la fecha cae en el día de descanso semanal del horario vigente ese día (sin mirar feriados). */
    public boolean esDescansoSemanal(Long empresaId, LocalDate fecha) {
        return horarioDelDia(empresaId, fecha).horasJornada().signum() == 0;
    }

    /** Día siguiente a la última planilla cerrada de la empresa ({@link #INICIO} si no hay ninguna). */
    LocalDate minimoEditable(Long empresaId) {
        return periodoRepository.findByEmpresaIdAndEstado(empresaId, "CERRADO").stream()
                .map(PeriodoPlanilla::getFechaFin)
                .max(LocalDate::compareTo)
                .map(fin -> fin.plusDays(1))
                .filter(d -> d.isAfter(INICIO))
                .orElse(INICIO);
    }

    private DiaHorarioDTO horarioDelDia(Long empresaId, LocalDate fecha) {
        int dia = fecha.getDayOfWeek().getValue();
        return repository
                .findFirstByEmpresaIdAndDiaSemanaAndVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(
                        empresaId, (short) dia, fecha)
                .map(this::aDto)
                .orElseGet(() -> diaPorDefecto(dia));
    }

    private TreeMap<LocalDate, List<DiaHorarioDTO>> versiones(Long empresaId) {
        TreeMap<LocalDate, List<DiaHorarioDTO>> versiones = new TreeMap<>();
        for (HorarioEmpresa h : repository.findByEmpresaIdOrderByVigenteDesdeAscDiaSemanaAsc(empresaId)) {
            versiones.computeIfAbsent(h.getVigenteDesde(), d -> new ArrayList<>()).add(aDto(h));
        }
        return versiones;
    }

    private static VersionHorarioDTO version(LocalDate desde, LocalDate hasta, LocalDate hoy,
                                             boolean porDefecto, List<DiaHorarioDTO> dias) {
        String estado = desde != null && desde.isAfter(hoy) ? "PROGRAMADO"
                : hasta != null && hasta.isBefore(hoy) ? "ANTERIOR"
                : "VIGENTE";
        return new VersionHorarioDTO(desde, hasta, estado, porDefecto, total(dias), dias);
    }

    private static List<DiaHorarioDTO> diasPorDefecto() {
        List<DiaHorarioDTO> dias = new ArrayList<>();
        for (int dia = 1; dia <= 7; dia++) {
            dias.add(diaPorDefecto(dia));
        }
        return dias;
    }

    private static BigDecimal total(List<DiaHorarioDTO> dias) {
        return dias.stream().map(DiaHorarioDTO::horasJornada).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String advertencia(BigDecimal total) {
        return total.compareTo(MAXIMO_SEMANAL) > 0
                ? "El horario suma " + total.stripTrailingZeros().toPlainString()
                        + " horas semanales y supera la jornada máxima de 48 horas. "
                        + "Las horas por encima de 48 deben pagarse como horas extra."
                : null;
    }

    static LocalDate hoy() {
        return LocalDate.now(CumpleanosService.ZONA_PERU);
    }

    private static String ddmm(LocalDate fecha) {
        return fecha.format(DDMMYYYY);
    }

    private DiaHorarioDTO aDto(HorarioEmpresa h) {
        return new DiaHorarioDTO(h.getDiaSemana().intValue(), h.getHorasJornada(), h.getMinutosRefrigerio());
    }
}
