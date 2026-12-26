package com.planillapro.backend.horario;

import com.planillapro.backend.asistencia.AsistenciaService;
import com.planillapro.backend.horario.dto.FeriadoDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeriadoServiceTest {

    @Mock
    private FeriadoRepository repository;

    @Mock
    private AsistenciaService asistenciaService;

    @Mock
    private AuthenticatedUserService authenticatedUserService;

    @Mock
    private com.planillapro.backend.asistencia.AuditoriaAsistencia auditoriaAsistencia;

    @Mock
    private com.planillapro.backend.periodo.PlanillasDesactualizadas planillasDesactualizadas;

    @InjectMocks
    private FeriadoService service;

    private static final LocalDate FECHA = LocalDate.of(2026, 10, 18);

    @Test
    void creaUnFeriadoPropioDeLaEmpresa() {
        when(repository.esFeriado(1L, FECHA)).thenReturn(false);
        when(repository.saveAndFlush(any(Feriado.class))).thenAnswer(i -> i.getArgument(0));
        when(asistenciaService.recalcularFecha(1L, FECHA)).thenReturn(3);

        FeriadoDTO creado = service.crear(1L, new FeriadoDTO(null, FECHA, "  Aniversario de la ciudad ", false));

        assertThat(creado.nombre()).isEqualTo("Aniversario de la ciudad");
        assertThat(creado.asistenciasRecalculadas()).isEqualTo(3);
        assertThat(creado.nacional()).isFalse();
        verify(authenticatedUserService).validarAccesoEmpresa(1L);
    }

    @Test
    void noRepiteUnaFechaQueYaEsFeriado() {
        when(repository.esFeriado(1L, FECHA)).thenReturn(true);

        assertThatThrownBy(() -> service.crear(1L, new FeriadoDTO(null, FECHA, "Otro", false)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Esa fecha ya es feriado");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void noBorraUnFeriadoNacional() {
        Feriado nacional = new Feriado();
        nacional.setId(5L);
        nacional.setFecha(LocalDate.of(2026, 12, 25));
        nacional.setNombre("Navidad");
        when(repository.findById(5L)).thenReturn(Optional.of(nacional));

        assertThatThrownBy(() -> service.eliminar(1L, 5L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Los feriados nacionales no se pueden eliminar");
        verify(repository, never()).delete(any());
    }

    @Test
    void noBorraElFeriadoDeOtraEmpresa() {
        Feriado ajeno = new Feriado();
        ajeno.setId(6L);
        ajeno.setEmpresaId(2L);
        when(repository.findById(6L)).thenReturn(Optional.of(ajeno));

        assertThatThrownBy(() -> service.eliminar(1L, 6L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("El feriado no existe");
        verify(repository, never()).delete(any());
    }

    @Test
    void alBorrarUnFeriadoPropioRecalculaEsaFecha() {
        Feriado propio = new Feriado();
        propio.setId(7L);
        propio.setEmpresaId(1L);
        propio.setFecha(FECHA);
        when(repository.findById(7L)).thenReturn(Optional.of(propio));
        when(asistenciaService.recalcularFecha(1L, FECHA)).thenReturn(2);

        assertThat(service.eliminar(1L, 7L)).isEqualTo(2);
        verify(repository).delete(propio);
    }

    @Test
    void conFeriadoNacionalNoRecalculaNada() {
        Feriado nacional = new Feriado();
        nacional.setId(8L);
        nacional.setFecha(FECHA);
        when(repository.findById(8L)).thenReturn(Optional.of(nacional));

        assertThatThrownBy(() -> service.eliminar(1L, 8L)).isInstanceOf(BusinessException.class);
        verify(asistenciaService, never()).recalcularFecha(any(), any());
    }
}
