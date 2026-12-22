package com.planillapro.backend.horario;

import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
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
import static org.mockito.ArgumentMatchers.anyLong;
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
    private AuthenticatedUserService authenticatedUserService;

    @InjectMocks
    private HorarioEmpresaService service;

    @Test
    void sinConfiguracionDevuelveHorarioPorDefecto() {
        when(repository.findByEmpresaIdOrderByDiaSemana(1L)).thenReturn(List.of());

        HorarioEmpresaDTO horario = service.obtener(1L);

        assertThat(horario.personalizado()).isFalse();
        assertThat(horario.dias()).hasSize(7);
        assertThat(horario.dias().get(0).horasJornada()).isEqualByComparingTo("8");
        assertThat(horario.dias().get(0).minutosRefrigerio()).isEqualTo(60);
        assertThat(horario.dias().get(6).horasJornada()).isEqualByComparingTo("0");
        assertThat(horario.horasSemanales()).isEqualByComparingTo("48");
        assertThat(horario.advertencia()).isNull();
    }

    @Test
    void guardaHorarioDeNueveHorasConSabadoCorto() {
        HorarioEmpresaDTO guardado = service.guardar(1L, horario("9", "3"));

        verify(repository).deleteByEmpresaId(1L);
        verify(repository, times(7)).save(any());
        assertThat(guardado.personalizado()).isTrue();
        assertThat(guardado.horasSemanales()).isEqualByComparingTo("48");
        assertThat(guardado.advertencia()).isNull();
    }

    @Test
    void avisaCuandoLaSemanaSuperaLas48Horas() {
        HorarioEmpresaDTO guardado = service.guardar(1L, horario("9", "7"));

        assertThat(guardado.horasSemanales()).isEqualByComparingTo("52");
        assertThat(guardado.advertencia()).contains("52").contains("48");
    }

    @Test
    void rechazaDiasRepetidos() {
        List<DiaHorarioDTO> dias = new ArrayList<>(horario("8", "8").dias());
        dias.set(6, new DiaHorarioDTO(1, BigDecimal.ZERO, 0));

        assertThatThrownBy(() -> service.guardar(1L, new HorarioEmpresaDTO(dias, null, null, null)))
                .isInstanceOf(BusinessException.class);
        verify(repository, never()).deleteByEmpresaId(anyLong());
    }

    @Test
    void noPuedeCambiarHorarioDeOtraEmpresa() {
        doThrow(new AccessDeniedAppException("sin acceso"))
                .when(authenticatedUserService).validarAccesoEmpresa(2L);

        assertThatThrownBy(() -> service.guardar(2L, horario("9", "3")))
                .isInstanceOf(AccessDeniedAppException.class);
        verify(repository, never()).deleteByEmpresaId(anyLong());
    }

    @Test
    void usaElDiaConfiguradoSegunLaFecha() {
        HorarioEmpresa viernes = new HorarioEmpresa();
        viernes.setDiaSemana((short) 5);
        viernes.setHorasJornada(new BigDecimal("9"));
        viernes.setMinutosRefrigerio(60);
        // 18/12/2026 es viernes
        when(repository.findByEmpresaIdAndDiaSemana(1L, (short) 5)).thenReturn(Optional.of(viernes));

        DiaHorarioDTO dia = service.diaDe(1L, LocalDate.of(2026, 12, 18));

        assertThat(dia.horasJornada()).isEqualByComparingTo("9");
    }

    @Test
    void unFeriadoTieneJornadaCeroAunqueSeaDiaLaborable() {
        // 08/12/2026 (martes) es feriado: Inmaculada Concepción
        when(repository.findByEmpresaIdAndDiaSemana(1L, (short) 2)).thenReturn(Optional.empty());
        when(feriadoRepository.esFeriado(1L, LocalDate.of(2026, 12, 8))).thenReturn(true);

        DiaHorarioDTO dia = service.diaDe(1L, LocalDate.of(2026, 12, 8));

        assertThat(dia.horasJornada()).isEqualByComparingTo("0");
        assertThat(dia.minutosRefrigerio()).isEqualTo(60);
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
