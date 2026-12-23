package com.planillapro.backend.horario;

import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Horario semanal de la empresa: cuántas horas de jornada y cuántos minutos de refrigerio
 * corresponden a cada día. Lo usa el cálculo de horas extra de asistencia.
 */
@Service
public class HorarioEmpresaService {

    /** Jornada máxima semanal (Constitución art. 25 y D.S. 007-2002-TR). */
    public static final BigDecimal MAXIMO_SEMANAL = new BigDecimal("48");

    private static final BigDecimal JORNADA_DEFECTO = new BigDecimal("8");
    private static final int REFRIGERIO_DEFECTO = 60;

    private final HorarioEmpresaRepository repository;
    private final FeriadoRepository feriadoRepository;
    private final AuthenticatedUserService authenticatedUserService;

    public HorarioEmpresaService(HorarioEmpresaRepository repository,
                                 FeriadoRepository feriadoRepository,
                                 AuthenticatedUserService authenticatedUserService) {
        this.repository = repository;
        this.feriadoRepository = feriadoRepository;
        this.authenticatedUserService = authenticatedUserService;
    }

    /** Horario por defecto: lunes a sábado 8 h con 60 min de refrigerio, domingo descanso. */
    public static DiaHorarioDTO diaPorDefecto(int diaSemana) {
        return diaSemana == DayOfWeek.SUNDAY.getValue()
                ? new DiaHorarioDTO(diaSemana, BigDecimal.ZERO, 0)
                : new DiaHorarioDTO(diaSemana, JORNADA_DEFECTO, REFRIGERIO_DEFECTO);
    }

    public HorarioEmpresaDTO obtener(Long empresaId) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        Map<Integer, HorarioEmpresa> guardados = repository.findByEmpresaIdOrderByDiaSemana(empresaId)
                .stream()
                .collect(Collectors.toMap(h -> h.getDiaSemana().intValue(), Function.identity()));

        List<DiaHorarioDTO> dias = new ArrayList<>();
        for (int dia = 1; dia <= 7; dia++) {
            HorarioEmpresa h = guardados.get(dia);
            dias.add(h == null ? diaPorDefecto(dia) : aDto(h));
        }

        return respuesta(dias, !guardados.isEmpty());
    }

    @Transactional
    public HorarioEmpresaDTO guardar(Long empresaId, HorarioEmpresaDTO request) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);

        Set<Integer> vistos = new HashSet<>();
        for (DiaHorarioDTO dia : request.dias()) {
            if (!vistos.add(dia.diaSemana())) {
                throw new BusinessException("El horario tiene días repetidos");
            }
        }

        repository.deleteByEmpresaId(empresaId);
        repository.flush();

        List<DiaHorarioDTO> dias = request.dias().stream()
                .sorted((a, b) -> a.diaSemana() - b.diaSemana())
                .toList();

        for (DiaHorarioDTO dia : dias) {
            HorarioEmpresa h = new HorarioEmpresa();
            h.setEmpresaId(empresaId);
            h.setDiaSemana(dia.diaSemana().shortValue());
            h.setHorasJornada(dia.horasJornada());
            h.setMinutosRefrigerio(dia.minutosRefrigerio());
            repository.save(h);
        }

        return respuesta(dias, true);
    }

    /**
     * Jornada y refrigerio que aplican a una fecha. Un feriado (nacional o de la empresa) tiene
     * jornada 0: lo trabajado ese día se paga como trabajo en descanso o feriado, al 100 %.
     * No valida acceso: lo usa el cálculo interno.
     */
    public DiaHorarioDTO diaDe(Long empresaId, LocalDate fecha) {
        int dia = fecha.getDayOfWeek().getValue();

        DiaHorarioDTO horario = repository.findByEmpresaIdAndDiaSemana(empresaId, (short) dia)
                .map(this::aDto)
                .orElseGet(() -> diaPorDefecto(dia));

        if (feriadoRepository.esFeriado(empresaId, fecha)) {
            return new DiaHorarioDTO(dia, BigDecimal.ZERO, horario.minutosRefrigerio());
        }
        return horario;
    }

    /** Si la fecha cae en el día de descanso semanal del horario (sin mirar feriados). */
    public boolean esDescansoSemanal(Long empresaId, LocalDate fecha) {
        int dia = fecha.getDayOfWeek().getValue();
        BigDecimal jornada = repository.findByEmpresaIdAndDiaSemana(empresaId, (short) dia)
                .map(HorarioEmpresa::getHorasJornada)
                .orElseGet(() -> diaPorDefecto(dia).horasJornada());
        return jornada.signum() == 0;
    }

    private HorarioEmpresaDTO respuesta(List<DiaHorarioDTO> dias, boolean personalizado) {
        BigDecimal total = dias.stream()
                .map(DiaHorarioDTO::horasJornada)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String advertencia = total.compareTo(MAXIMO_SEMANAL) > 0
                ? "El horario suma " + total.stripTrailingZeros().toPlainString()
                        + " horas semanales y supera la jornada máxima de 48 horas. "
                        + "Las horas por encima de 48 deben pagarse como horas extra."
                : null;

        return new HorarioEmpresaDTO(dias, total, personalizado, advertencia);
    }

    private DiaHorarioDTO aDto(HorarioEmpresa h) {
        return new DiaHorarioDTO(h.getDiaSemana().intValue(), h.getHorasJornada(), h.getMinutosRefrigerio());
    }
}
