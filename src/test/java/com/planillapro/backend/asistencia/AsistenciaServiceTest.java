package com.planillapro.backend.asistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.planillapro.backend.asistencia.dto.AsistenciaRequestDTO;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

@ExtendWith(MockitoExtension.class)
class AsistenciaServiceTest {

    private static final LocalDate FECHA = LocalDate.of(2026, 12, 1);

    @Mock
    private AsistenciaRepository asistenciaRepository;

    @Mock
    private TrabajadorRepository trabajadorRepository;

    @Mock
    private AuthenticatedUserService authenticatedUserService;

    @InjectMocks
    private AsistenciaService asistenciaService;

    @Test
    void noPuedeListarAsistenciasDeOtraEmpresa() {
        doThrow(new AccessDeniedAppException("sin acceso"))
                .when(authenticatedUserService).validarAccesoEmpresa(2L);

        assertThatThrownBy(() -> asistenciaService.listarPorEmpresa(2L))
                .isInstanceOf(AccessDeniedAppException.class);

        verify(asistenciaRepository, never()).findByEmpresaIdOrderByFechaDesc(2L);
    }

    @Test
    void noPuedeVerAsistenciaDeOtraEmpresaPorId() {
        when(asistenciaRepository.findById(5L)).thenReturn(Optional.of(asistencia(2L)));
        doThrow(new AccessDeniedAppException("sin acceso"))
                .when(authenticatedUserService).validarAccesoEmpresa(2L);

        assertThatThrownBy(() -> asistenciaService.buscarPorId(5L))
                .isInstanceOf(AccessDeniedAppException.class);
    }

    @Test
    void noPuedeEliminarAsistenciaDeOtraEmpresa() {
        when(asistenciaRepository.findById(5L)).thenReturn(Optional.of(asistencia(2L)));
        doThrow(new AccessDeniedAppException("sin acceso"))
                .when(authenticatedUserService).validarAccesoEmpresa(2L);

        assertThatThrownBy(() -> asistenciaService.eliminar(5L))
                .isInstanceOf(AccessDeniedAppException.class);

        verify(asistenciaRepository, never()).delete(any());
    }

    @Test
    void noPuedeRegistrarAsistenciaATrabajadorDeOtraEmpresa() {
        when(trabajadorRepository.findById(10L)).thenReturn(Optional.of(trabajador(10L, 2L)));

        assertThatThrownBy(() -> asistenciaService.crear(request(1L, 10L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("El trabajador no pertenece a la empresa indicada");

        verify(asistenciaRepository, never()).save(any());
    }

    @Test
    void asistenciaDuplicadaDevuelveErrorDeNegocio() {
        when(trabajadorRepository.findById(10L)).thenReturn(Optional.of(trabajador(10L, 1L)));
        when(asistenciaRepository.existsByTrabajadorIdAndFecha(10L, FECHA)).thenReturn(true);

        assertThatThrownBy(() -> asistenciaService.crear(request(1L, 10L)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void actualizarNoPuedeDuplicarFechaDeOtroRegistro() {
        when(asistenciaRepository.findById(5L)).thenReturn(Optional.of(asistencia(1L)));
        when(trabajadorRepository.findById(10L)).thenReturn(Optional.of(trabajador(10L, 1L)));
        when(asistenciaRepository.existsByTrabajadorIdAndFechaAndIdNot(10L, FECHA, 5L)).thenReturn(true);

        assertThatThrownBy(() -> asistenciaService.actualizar(5L, request(1L, 10L)))
                .isInstanceOf(BusinessException.class);

        verify(asistenciaRepository, never()).save(any());
    }

    @Test
    void asistenciaInexistenteDevuelveNotFound() {
        when(asistenciaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> asistenciaService.buscarPorId(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rangoDeFechasInvertidoEsRechazado() {
        assertThatThrownBy(() -> asistenciaService.listarPorEmpresaYFechas(1L, FECHA, FECHA.minusDays(1)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void crearCalculaHorasDescontandoRefrigerio() {
        when(trabajadorRepository.findById(10L)).thenReturn(Optional.of(trabajador(10L, 1L)));
        when(asistenciaRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AsistenciaRequestDTO request = request(1L, 10L);
        request.setHoraEntrada(LocalTime.of(8, 0));
        request.setHoraSalida(LocalTime.of(19, 0));

        var response = asistenciaService.crear(request);

        assertThat(response.getHorasTrabajadas()).isEqualByComparingTo(new BigDecimal("10.00"));
        assertThat(response.getHorasExtra()).isEqualByComparingTo(new BigDecimal("2.00"));
    }

    private AsistenciaRequestDTO request(Long empresaId, Long trabajadorId) {
        AsistenciaRequestDTO request = new AsistenciaRequestDTO();
        request.setEmpresaId(empresaId);
        request.setTrabajadorId(trabajadorId);
        request.setFecha(FECHA);
        request.setEstado("ASISTIO");
        return request;
    }

    private Asistencia asistencia(Long empresaId) {
        Asistencia asistencia = new Asistencia();
        asistencia.setEmpresaId(empresaId);
        asistencia.setTrabajadorId(10L);
        asistencia.setFecha(FECHA);
        return asistencia;
    }

    private Trabajador trabajador(Long id, Long empresaId) {
        Empresa empresa = new Empresa();
        empresa.setId(empresaId);

        Trabajador trabajador = new Trabajador();
        trabajador.setId(id);
        trabajador.setEmpresa(empresa);
        trabajador.setNombres("Ana");
        trabajador.setApellidos("Pérez");
        return trabajador;
    }
}
