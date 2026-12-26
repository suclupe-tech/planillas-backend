package com.planillapro.backend.asistencia;

import java.util.List;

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
import com.planillapro.backend.horario.HorarioEmpresaService;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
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

    @Mock
    private HorarioEmpresaService horarioEmpresaService;

    @Mock
    private com.planillapro.backend.horario.ExcepcionDescanso excepcionDescanso;

    @Mock
    private com.planillapro.backend.asistencia.AuditoriaAsistencia auditoriaAsistencia;

    @Mock
    private com.planillapro.backend.periodo.PlanillasDesactualizadas planillasDesactualizadas;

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
        when(horarioEmpresaService.diaDe(1L, FECHA)).thenReturn(HorarioEmpresaService.diaPorDefecto(2));

        AsistenciaRequestDTO request = request(1L, 10L);
        request.setHoraEntrada(LocalTime.of(8, 0));
        request.setHoraSalida(LocalTime.of(19, 0));

        var response = asistenciaService.crear(request);

        assertThat(response.getHorasTrabajadas()).isEqualByComparingTo(new BigDecimal("10.00"));
        assertThat(response.getHorasExtra()).isEqualByComparingTo(new BigDecimal("2.00"));
    }

    @Test
    void jornadaDeNueveHorasNoGeneraExtraHastaLasSeis() {
        DiaHorarioDTO lunes = new DiaHorarioDTO(1, new BigDecimal("9"), 60);

        BigDecimal[] horas = AsistenciaService.calcularHoras(LocalTime.of(8, 0), LocalTime.of(18, 0), lunes);
        assertThat(horas[0]).isEqualByComparingTo("9.00");
        assertThat(horas[1]).isEqualByComparingTo("0.00");

        horas = AsistenciaService.calcularHoras(LocalTime.of(8, 0), LocalTime.of(19, 30), lunes);
        assertThat(horas[0]).isEqualByComparingTo("10.50");
        assertThat(horas[1]).isEqualByComparingTo("1.50");
    }

    @Test
    void sabadoSinRefrigerioCuentaTodoComoTrabajado() {
        DiaHorarioDTO sabado = new DiaHorarioDTO(6, new BigDecimal("3"), 0);

        BigDecimal[] horas = AsistenciaService.calcularHoras(LocalTime.of(8, 0), LocalTime.of(12, 0), sabado);

        assertThat(horas[0]).isEqualByComparingTo("4.00");
        assertThat(horas[1]).isEqualByComparingTo("1.00");
    }

    @Test
    void diaDeDescansoTrabajadoNoEsHoraExtraSinoTrabajoEnDescanso() {
        DiaHorarioDTO domingo = HorarioEmpresaService.diaPorDefecto(7);

        BigDecimal[] horas = AsistenciaService.calcularHoras(LocalTime.of(8, 0), LocalTime.of(13, 0), domingo);

        assertThat(horas[0]).isEqualByComparingTo("5.00");
        assertThat(horas[1]).isEqualByComparingTo("0");
        assertThat(horas[2]).isEqualByComparingTo("5.00");
    }

    @Test
    void diaLaborableNoTieneHorasDeDescanso() {
        BigDecimal[] horas = AsistenciaService.calcularHoras(
                LocalTime.of(8, 0), LocalTime.of(19, 0), HorarioEmpresaService.diaPorDefecto(1));

        assertThat(horas[1]).isEqualByComparingTo("2.00");
        assertThat(horas[2]).isEqualByComparingTo("0");
    }

    // Semana del lunes 09/11/2026 al domingo 15/11/2026.
    private static final LocalDate DOMINGO = LocalDate.of(2026, 11, 15);

    private static Asistencia trabajado(LocalDate fecha, String horasDescanso) {
        Asistencia a = new Asistencia();
        org.springframework.test.util.ReflectionTestUtils.setField(a, "id", 10L);
        a.setEmpresaId(1L);
        a.setTrabajadorId(7L);
        a.setFecha(fecha);
        a.setHorasDescanso(new BigDecimal(horasDescanso));
        return a;
    }

    @Test
    void descansoSustitutorioSoloAplicaSiTrabajoEnDescanso() {
        assertThatThrownBy(() -> AsistenciaService.validarFechaSustitutoria(
                trabajado(LocalDate.of(2026, 11, 16), "0"), LocalDate.of(2026, 11, 18), false, true))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("solo aplica");
    }

    @Test
    void descansoSustitutorioNoPuedeSerElMismoDia() {
        assertThatThrownBy(() -> AsistenciaService.validarFechaSustitutoria(trabajado(DOMINGO, "5"), DOMINGO, true, true))
                .hasMessage("El día libre a cambio debe ser distinto del día trabajado");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"2026-11-09", "2026-11-11", "2026-11-14"})
    void descansoSemanalSeCompensaEnLaMismaSemanaDeLunesADomingo(String dia) {
        AsistenciaService.validarFechaSustitutoria(trabajado(DOMINGO, "5"), LocalDate.parse(dia), true, true);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"2026-11-08", "2026-11-16", "2026-11-18", "2027-01-05"})
    void descansoSemanalFueraDeLaSemanaPagaElCienPorCiento(String dia) {
        assertThatThrownBy(() -> AsistenciaService.validarFechaSustitutoria(trabajado(DOMINGO, "5"), LocalDate.parse(dia), true, true))
                .hasMessageContaining("misma semana (del lunes 09/11/2026 al domingo 15/11/2026)")
                .hasMessageContaining("art. 3");
    }

    @Test
    void feriadoTrabajadoSinPlazoLegalPeroConLimiteDeNoventaDias() {
        LocalDate feriado = LocalDate.of(2026, 12, 8);   // martes
        AsistenciaService.validarFechaSustitutoria(trabajado(feriado, "8"), LocalDate.of(2027, 1, 20), false, true);
        AsistenciaService.validarFechaSustitutoria(trabajado(feriado, "8"), LocalDate.of(2026, 12, 2), false, true);
        assertThatThrownBy(() -> AsistenciaService.validarFechaSustitutoria(
                trabajado(feriado, "8"), feriado.plusDays(91), false, true))
                .hasMessageContaining("90 días");
    }

    @Test
    void elDiaLibreTieneQueSerLaborable() {
        assertThatThrownBy(() -> AsistenciaService.validarFechaSustitutoria(
                trabajado(DOMINGO, "5"), LocalDate.of(2026, 11, 14), true, false))
                .hasMessageContaining("ya es día de descanso o feriado");
    }

    @Test
    void elDiaLibreNoPuedeTenerHorasTrabajadas() {
        when(horarioEmpresaService.esDescansoSemanal(1L, DOMINGO)).thenReturn(true);
        when(horarioEmpresaService.diaDe(1L, LocalDate.of(2026, 11, 11))).thenReturn(HorarioEmpresaService.diaPorDefecto(3));
        Asistencia miercoles = trabajado(LocalDate.of(2026, 11, 11), "0");
        org.springframework.test.util.ReflectionTestUtils.setField(miercoles, "id", 11L);
        miercoles.setHorasTrabajadas(new BigDecimal("8"));
        when(asistenciaRepository.findByTrabajadorIdAndFecha(7L, LocalDate.of(2026, 11, 11))).thenReturn(Optional.of(miercoles));

        assertThatThrownBy(() -> asistenciaService.aplicarDescansoSustitutorio(trabajado(DOMINGO, "5"), LocalDate.of(2026, 11, 11)))
                .hasMessageContaining("tiene horas trabajadas");
    }

    @Test
    void unDiaLibreCompensaUnSoloDiaTrabajado() {
        LocalDate sabado = LocalDate.of(2026, 11, 14);
        when(horarioEmpresaService.esDescansoSemanal(1L, DOMINGO)).thenReturn(true);
        when(horarioEmpresaService.diaDe(1L, sabado)).thenReturn(HorarioEmpresaService.diaPorDefecto(6));
        Asistencia otroDia = trabajado(LocalDate.of(2026, 11, 10), "4");
        org.springframework.test.util.ReflectionTestUtils.setField(otroDia, "id", 99L);
        when(asistenciaRepository.findByTrabajadorIdAndFechaDescansoSustitutorio(7L, sabado)).thenReturn(List.of(otroDia));

        assertThatThrownBy(() -> asistenciaService.aplicarDescansoSustitutorio(trabajado(DOMINGO, "5"), sabado))
                .hasMessageContaining("un día libre compensa un solo día");
    }

    @Test
    void descansoSustitutorioValidoSeGuardaYSePuedeQuitar() {
        LocalDate miercoles = LocalDate.of(2026, 11, 11);
        when(horarioEmpresaService.esDescansoSemanal(1L, DOMINGO)).thenReturn(true);
        when(horarioEmpresaService.diaDe(1L, miercoles)).thenReturn(HorarioEmpresaService.diaPorDefecto(3));
        when(asistenciaRepository.findByTrabajadorIdAndFecha(7L, miercoles)).thenReturn(Optional.empty());
        Asistencia domingo = trabajado(DOMINGO, "5");

        asistenciaService.aplicarDescansoSustitutorio(domingo, miercoles);
        assertThat(domingo.getFechaDescansoSustitutorio()).isEqualTo(miercoles);

        asistenciaService.aplicarDescansoSustitutorio(domingo, null);
        assertThat(domingo.getFechaDescansoSustitutorio()).isNull();
    }

    @Test
    void alVolverseFeriadoLaAsistenciaPasaADescanso() {
        LocalDate dia = LocalDate.of(2026, 10, 19); // lunes
        Asistencia a = new Asistencia();
        a.setEmpresaId(1L);
        a.setFecha(dia);
        a.setEstado("ASISTIO");
        a.setHoraEntrada(LocalTime.of(8, 0));
        a.setHoraSalida(LocalTime.of(17, 0));
        a.setHorasTrabajadas(new BigDecimal("8"));
        a.setHorasExtra(BigDecimal.ZERO);
        a.setHorasDescanso(BigDecimal.ZERO);
        when(asistenciaRepository.findByEmpresaIdAndFechaBetweenOrderByFechaDesc(1L, dia, dia)).thenReturn(List.of(a));
        when(horarioEmpresaService.diaDe(1L, dia)).thenReturn(new DiaHorarioDTO(1, BigDecimal.ZERO, 60));

        int cambiadas = asistenciaService.recalcularFecha(1L, dia);

        assertThat(cambiadas).isEqualTo(1);
        assertThat(a.getHorasDescanso()).isEqualByComparingTo("8");
        assertThat(a.getHorasExtra()).isEqualByComparingTo("0");
        verify(asistenciaRepository).save(a);
    }

    @Test
    void alQuitarseElFeriadoSeQuitaElDescansoSustitutorio() {
        LocalDate dia = LocalDate.of(2026, 10, 19);
        Asistencia a = new Asistencia();
        a.setEmpresaId(1L);
        a.setFecha(dia);
        a.setEstado("ASISTIO");
        a.setHoraEntrada(LocalTime.of(8, 0));
        a.setHoraSalida(LocalTime.of(17, 0));
        a.setHorasTrabajadas(new BigDecimal("8"));
        a.setHorasExtra(BigDecimal.ZERO);
        a.setHorasDescanso(new BigDecimal("8"));
        a.setFechaDescansoSustitutorio(LocalDate.of(2026, 10, 21));
        when(asistenciaRepository.findByEmpresaIdAndFechaBetweenOrderByFechaDesc(1L, dia, dia)).thenReturn(List.of(a));
        when(horarioEmpresaService.diaDe(1L, dia)).thenReturn(HorarioEmpresaService.diaPorDefecto(1));

        assertThat(asistenciaService.recalcularFecha(1L, dia)).isEqualTo(1);
        assertThat(a.getHorasDescanso()).isEqualByComparingTo("0");
        assertThat(a.getFechaDescansoSustitutorio()).isNull();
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
