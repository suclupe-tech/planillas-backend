package com.planillapro.backend.horario;

import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HorarioEmpresaServiceTest {

    @Mock
    private HorarioEmpresaRepository repository;

    @Mock
    private FeriadoRepository feriadoRepository;

    @Mock
    private PeriodoPlanillaRepository periodoRepository;

    @Mock
    private AuthenticatedUserService authenticatedUserService;

    private static final LocalDate HOY = LocalDate.of(2026, 12, 26);

    @InjectMocks
    private HorarioEmpresaService service;

    @Test
    void sinConfiguracionDevuelveHorarioPorDefecto() {
        when(repository.findByEmpresaIdOrderByVigenteDesdeAscDiaSemanaAsc(1L)).thenReturn(List.of());

        HorarioEmpresaDTO horario = service.obtener(1L, HOY);

        assertThat(horario.personalizado()).isFalse();
        assertThat(horario.dias()).hasSize(7);
        assertThat(horario.dias().get(0).horasJornada()).isEqualByComparingTo("8");
        assertThat(horario.dias().get(0).minutosRefrigerio()).isEqualTo(60);
        assertThat(horario.dias().get(6).horasJornada()).isEqualByComparingTo("0");
        assertThat(horario.horasSemanales()).isEqualByComparingTo("48");
        assertThat(horario.advertencia()).isNull();
        assertThat(horario.versiones()).isEmpty();
    }

    @Test
    void elPrimerHorarioSinFechaRigeDesdeElInicio() {
        when(repository.findByEmpresaIdOrderByVigenteDesdeAscDiaSemanaAsc(1L)).thenReturn(List.of());

        HorarioEmpresaService.Vigencia v = service.guardar(1L, horario("9", "3"), HOY);

        assertThat(v.desde()).isEqualTo(HorarioEmpresaService.INICIO);
        assertThat(v.hasta()).isNull();
        verify(repository).deleteByEmpresaIdAndVigenteDesde(1L, HorarioEmpresaService.INICIO);
        verify(repository, times(7)).save(any());
    }

    @Test
    void unCambioSinFechaRigeDesdeHoy() {
        when(repository.findByEmpresaIdOrderByVigenteDesdeAscDiaSemanaAsc(1L))
                .thenReturn(version(HorarioEmpresaService.INICIO));

        HorarioEmpresaService.Vigencia v = service.guardar(1L, horario("9", "3"), HOY);

        assertThat(v.desde()).isEqualTo(HOY);
    }

    @Test
    void avisaCuandoLaSemanaSuperaLas48Horas() {
        HorarioEmpresa h = new HorarioEmpresa();
        List<HorarioEmpresa> filas = new ArrayList<>();
        for (DiaHorarioDTO d : horario("9", "7").dias()) {
            h = new HorarioEmpresa();
            h.setVigenteDesde(HorarioEmpresaService.INICIO);
            h.setDiaSemana(d.diaSemana().shortValue());
            h.setHorasJornada(d.horasJornada());
            h.setMinutosRefrigerio(d.minutosRefrigerio());
            filas.add(h);
        }
        when(repository.findByEmpresaIdOrderByVigenteDesdeAscDiaSemanaAsc(1L)).thenReturn(filas);

        HorarioEmpresaDTO horario = service.obtener(1L, HOY);

        assertThat(horario.personalizado()).isTrue();
        assertThat(horario.horasSemanales()).isEqualByComparingTo("52");
        assertThat(horario.advertencia()).contains("52").contains("48");
    }

    @Test
    void noPermiteQueElCambioRijaDentroDeUnaPlanillaCerrada() {
        PeriodoPlanilla noviembre = new PeriodoPlanilla();
        noviembre.setFechaInicio(LocalDate.of(2026, 11, 1));
        noviembre.setFechaFin(LocalDate.of(2026, 11, 30));
        when(periodoRepository.findByEmpresaIdAndEstado(1L, "CERRADO")).thenReturn(List.of(noviembre));

        assertThatThrownBy(() -> service.guardar(1L, horario("9", "3", LocalDate.of(2026, 11, 20)), HOY))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("30/11/2026").hasMessageContaining("01/12/2026");
        verify(repository, never()).save(any());
    }

    @Test
    void noPermiteProgramarConMasDeUnAnioDeAnticipacion() {
        assertThatThrownBy(() -> service.guardar(1L, horario("9", "3", HOY.plusMonths(13)), HOY))
                .isInstanceOf(BusinessException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void noSeCancelaUnHorarioQueYaEmpezo() {
        when(repository.existsByEmpresaIdAndVigenteDesde(1L, HOY)).thenReturn(true);

        assertThatThrownBy(() -> service.cancelarProgramado(1L, HOY, HOY))
                .isInstanceOf(BusinessException.class);
        verify(repository, never()).deleteByEmpresaIdAndVigenteDesde(any(), any());
    }

    @Test
    void rechazaDiasRepetidos() {
        List<DiaHorarioDTO> dias = new ArrayList<>(horario("8", "8").dias());
        dias.set(6, new DiaHorarioDTO(1, BigDecimal.ZERO, 0));

        assertThatThrownBy(() -> service.guardar(1L, new HorarioEmpresaDTO(dias, null, null, null), HOY))
                .isInstanceOf(BusinessException.class);
        verify(repository, never()).deleteByEmpresaIdAndVigenteDesde(any(), any());
    }

    @Test
    void noPuedeCambiarHorarioDeOtraEmpresa() {
        doThrow(new AccessDeniedAppException("sin acceso"))
                .when(authenticatedUserService).validarAccesoEmpresa(2L);

        assertThatThrownBy(() -> service.guardar(2L, horario("9", "3"), HOY))
                .isInstanceOf(AccessDeniedAppException.class);
        verify(repository, never()).deleteByEmpresaIdAndVigenteDesde(any(), any());
    }

    @Test
    void usaElDiaConfiguradoSegunLaFecha() {
        HorarioEmpresa viernes = new HorarioEmpresa();
        viernes.setDiaSemana((short) 5);
        viernes.setHorasJornada(new BigDecimal("9"));
        viernes.setMinutosRefrigerio(60);
        // 18/12/2026 es viernes
        when(repository.findFirstByEmpresaIdAndDiaSemanaAndVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(
                1L, (short) 5, LocalDate.of(2026, 12, 18))).thenReturn(Optional.of(viernes));

        DiaHorarioDTO dia = service.diaDe(1L, LocalDate.of(2026, 12, 18));

        assertThat(dia.horasJornada()).isEqualByComparingTo("9");
    }

    @Test
    void unFeriadoTieneJornadaCeroAunqueSeaDiaLaborable() {
        // 08/12/2026 (martes) es feriado: Inmaculada Concepción
        when(repository.findFirstByEmpresaIdAndDiaSemanaAndVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(
                1L, (short) 2, LocalDate.of(2026, 12, 8))).thenReturn(Optional.empty());
        when(feriadoRepository.esFeriado(1L, LocalDate.of(2026, 12, 8))).thenReturn(true);

        DiaHorarioDTO dia = service.diaDe(1L, LocalDate.of(2026, 12, 8));

        assertThat(dia.horasJornada()).isEqualByComparingTo("0");
        assertThat(dia.minutosRefrigerio()).isEqualTo(60);
    }

    private HorarioEmpresaDTO horario(String semana, String sabado, LocalDate desde) {
        return HorarioEmpresaDTO.pedido(horario(semana, sabado).dias(), desde);
    }

    /** Una versión guardada del horario por defecto, desde la fecha indicada. */
    private List<HorarioEmpresa> version(LocalDate desde) {
        List<HorarioEmpresa> filas = new ArrayList<>();
        for (int d = 1; d <= 7; d++) {
            HorarioEmpresa h = new HorarioEmpresa();
            h.setVigenteDesde(desde);
            h.setDiaSemana((short) d);
            h.setHorasJornada(HorarioEmpresaService.diaPorDefecto(d).horasJornada());
            h.setMinutosRefrigerio(HorarioEmpresaService.diaPorDefecto(d).minutosRefrigerio());
            filas.add(h);
        }
        return filas;
    }

    /** Lunes a viernes con la jornada indicada (60 min), sábado sin refrigerio y domingo descanso. */
    private HorarioEmpresaDTO horario(String semana, String sabado) {
        List<DiaHorarioDTO> dias = new ArrayList<>();
        for (int d = 1; d <= 5; d++) {
            dias.add(new DiaHorarioDTO(d, new BigDecimal(semana), 60));
        }
        dias.add(new DiaHorarioDTO(6, new BigDecimal(sabado), 0));
        dias.add(new DiaHorarioDTO(7, BigDecimal.ZERO, 0));
        return new HorarioEmpresaDTO(dias, null, null, null);
    }
}
