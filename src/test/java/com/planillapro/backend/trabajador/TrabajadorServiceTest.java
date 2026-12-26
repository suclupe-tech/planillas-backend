package com.planillapro.backend.trabajador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.dto.TrabajadorRequestDTO;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TrabajadorServiceTest {

    @Mock
    private TrabajadorRepository trabajadorRepository;

    @Mock
    private EmpresaRepository empresaRepository;

    @Mock
    private AuthenticatedUserService authenticatedUserService;

    @Mock
    private com.planillapro.backend.ocupacion.OcupacionSunatRepository ocupacionSunatRepository;

    @Mock
    private com.planillapro.backend.planilla.AuditoriaPlanillaService auditoria;

    @Mock
    private com.planillapro.backend.planilla.DetallePlanillaRepository detallePlanillaRepository;

    @Mock
    private com.planillapro.backend.periodo.PlanillasDesactualizadas planillasDesactualizadas;

    @InjectMocks
    private TrabajadorService trabajadorService;

    @BeforeEach
    void usuarioDeLaEmpresa1() {
        when(authenticatedUserService.obtenerRolActual()).thenReturn("ADMIN_EMPRESA");
        when(authenticatedUserService.obtenerEmpresaIdActual()).thenReturn(1L);
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa()));
        when(trabajadorRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void sinDatosPrevisionalesQuedaEnOnpSinAsignacionFamiliar() {
        var response = trabajadorService.crear(request());

        assertThat(response.getSistemaPension()).isEqualTo("ONP");
        assertThat(response.getAfp()).isNull();
        assertThat(response.getTieneAsignacionFamiliar()).isFalse();
    }

    @Test
    void afpSinIndicarCualEsRechazado() {
        TrabajadorRequestDTO request = request();
        request.setSistemaPension("AFP");

        assertThatThrownBy(() -> trabajadorService.crear(request))
                .isInstanceOf(BusinessException.class);

        verify(trabajadorRepository, never()).save(any());
    }

    @Test
    void afpCompletoSeGuarda() {
        TrabajadorRequestDTO request = request();
        request.setSistemaPension("AFP");
        request.setAfp("PRIMA");
        request.setTipoComisionAfp("FLUJO");
        request.setTieneAsignacionFamiliar(true);

        var response = trabajadorService.crear(request);

        assertThat(response.getSistemaPension()).isEqualTo("AFP");
        assertThat(response.getAfp()).isEqualTo("PRIMA");
        assertThat(response.getTipoComisionAfp()).isEqualTo("FLUJO");
        assertThat(response.getTieneAsignacionFamiliar()).isTrue();
    }

    @Test
    void pasarDeAfpAOnpBorraLosDatosDeAfp() {
        Trabajador existente = trabajadorEnAfp();
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));

        TrabajadorRequestDTO request = request();
        request.setSistemaPension("ONP");

        var response = trabajadorService.actualizar(7L, request);

        assertThat(response.getSistemaPension()).isEqualTo("ONP");
        assertThat(response.getAfp()).isNull();
        assertThat(response.getTipoComisionAfp()).isNull();
        assertThat(response.getCuspp()).isNull();
    }

    @Test
    void actualizarSinDatosPrevisionalesConservaLosGuardados() {
        Trabajador existente = trabajadorEnAfp();
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));

        var response = trabajadorService.actualizar(7L, request());

        assertThat(response.getSistemaPension()).isEqualTo("AFP");
        assertThat(response.getAfp()).isEqualTo("HABITAT");
        assertThat(response.getTieneAsignacionFamiliar()).isTrue();
    }

    @Test
    void codigoDeMarcacionRepetidoEnLaEmpresaEsRechazado() {
        Trabajador otro = trabajadorEnAfp();
        otro.setId(8L);
        when(trabajadorRepository.findByEmpresaIdAndCodigoMarcacion(1L, "000101")).thenReturn(Optional.of(otro));

        TrabajadorRequestDTO request = request();
        request.setCodigoMarcacion(" 000101 ");

        assertThatThrownBy(() -> trabajadorService.crear(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("000101");
        verify(trabajadorRepository, never()).save(any());
    }

    @Test
    void codigoDeMarcacionSeGuardaSinEspaciosYVacioQuedaNulo() {
        TrabajadorRequestDTO request = request();
        request.setCodigoMarcacion(" 000101 ");
        assertThat(trabajadorService.crear(request).getCodigoMarcacion()).isEqualTo("000101");

        request.setCodigoMarcacion("  ");
        assertThat(trabajadorService.crear(request).getCodigoMarcacion()).isNull();
    }

    @Test
    void marcarloFueraDeLaJornadaQuedaEnLaAuditoria() {
        Trabajador existente = trabajadorEnAfp();
        existente.setSueldoBase(new BigDecimal("2000"));
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));

        TrabajadorRequestDTO request = request();
        request.setExclusionJornada("DIRECCION");
        request.setSueldoBase(new BigDecimal("2500.00"));
        trabajadorService.actualizar(7L, request);

        verify(auditoria).registrar(any(), isNull(), same(existente), isNull(),
                eq(TrabajadorService.ACCION_DATOS_PAGO),
                eq("Sueldo: 2000.00 → 2500.00; Sin horas extra (fuera de jornada máxima): no → dirección"));
    }

    @Test
    void editarSinTocarElPagoNoEnsuciaLaAuditoria() {
        Trabajador existente = trabajadorEnAfp();
        existente.setSueldoBase(new BigDecimal("2000"));
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));

        TrabajadorRequestDTO request = request();
        request.setTelefono("999888777");
        request.setCargo("Otro cargo");
        trabajadorService.actualizar(7L, request);

        verify(auditoria, never()).registrar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void quitarLaExcepcionYCambiarDePensionTambienQuedan() {
        Trabajador existente = trabajadorEnAfp();
        existente.setSueldoBase(new BigDecimal("2000"));
        existente.setExcepcionDescanso("FAMILIAR");
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));

        TrabajadorRequestDTO request = request();
        request.setSistemaPension("ONP");
        request.setTieneAsignacionFamiliar(false);
        trabajadorService.actualizar(7L, request);

        verify(auditoria).registrar(any(), isNull(), same(existente), isNull(),
                eq(TrabajadorService.ACCION_DATOS_PAGO),
                eq("Asignación familiar: sí → no; Pensión: AFP HABITAT (MIXTA) → ONP; "
                        + "Sin recargo por descanso (art. 5): familiar del empleador → no"));
    }

    @Test
    void registrarloYaExceptuadoQuedaEnLaAuditoria() {
        TrabajadorRequestDTO request = request();
        request.setExcepcionDescanso("DIRECCION");
        trabajadorService.crear(request);

        verify(auditoria, times(1)).registrar(any(), isNull(), any(), isNull(),
                eq(TrabajadorService.ACCION_DATOS_PAGO),
                eq("Al registrarlo: Sin recargo por descanso (art. 5): no → dirección"));
    }

    @Test
    void registrarloEnRegimenNormalNoGeneraAuditoria() {
        trabajadorService.crear(request());

        verify(auditoria, never()).registrar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void moverLasFechasQueDefinenLaLiquidacionQuedaEnLaAuditoria() {
        Trabajador existente = trabajadorEnAfp();
        existente.setSueldoBase(new BigDecimal("2000"));
        existente.setFechaIngreso(LocalDate.of(2026, 1, 1));
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));

        TrabajadorRequestDTO request = request();
        request.setFechaIngreso(LocalDate.of(2025, 6, 1));
        request.setFechaCese(LocalDate.of(2026, 12, 31));
        trabajadorService.actualizar(7L, request);

        verify(auditoria).registrar(any(), isNull(), same(existente), isNull(),
                eq(TrabajadorService.ACCION_DATOS_PAGO),
                eq("Ingreso: 01/01/2026 → 01/06/2025; Cese: sin fecha → 31/12/2026"));
    }

    @Test
    void moverElIngresoConPlanillasCerradasLoDiceEnLaAuditoria() {
        Trabajador existente = trabajadorEnAfp();
        existente.setSueldoBase(new BigDecimal("2000"));
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));
        when(detallePlanillaRepository.periodosCerradosDelTrabajador(7L))
                .thenReturn(java.util.List.of(periodo(1L, "Octubre"), periodo(2L, "Noviembre")));

        TrabajadorRequestDTO request = request();
        request.setFechaIngreso(LocalDate.of(2025, 6, 1));
        trabajadorService.actualizar(7L, request);

        verify(auditoria).registrar(any(), isNull(), same(existente), isNull(),
                eq(TrabajadorService.ACCION_DATOS_PAGO),
                eq("Ingreso: 01/01/2026 → 01/06/2025 (ya tenía 2 planillas cerradas, que no se recalculan)"));
    }

    @Test
    void cambiarElSueldoNoMencionaLasPlanillasCerradas() {
        Trabajador existente = trabajadorEnAfp();
        existente.setSueldoBase(new BigDecimal("1800"));
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));
        when(detallePlanillaRepository.periodosCerradosDelTrabajador(7L))
                .thenReturn(java.util.List.of(periodo(1L, "Octubre")));

        trabajadorService.actualizar(7L, request());

        verify(auditoria).registrar(any(), isNull(), same(existente), isNull(),
                eq(TrabajadorService.ACCION_DATOS_PAGO), eq("Sueldo: 1800.00 → 2000.00"));
    }

    @Test
    void listaLasPlanillasCerradasDeLaMasReciente() {
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(trabajadorEnAfp()));
        when(detallePlanillaRepository.periodosCerradosDelTrabajador(7L))
                .thenReturn(java.util.List.of(periodo(1L, "Octubre"), periodo(2L, "Noviembre")));

        assertThat(trabajadorService.planillasCerradas(7L))
                .extracting(com.planillapro.backend.trabajador.dto.PlanillaCerradaDTO::nombre)
                .containsExactly("Noviembre", "Octubre");
    }

    @Test
    void noVeLasPlanillasCerradasDeOtraEmpresa() {
        Trabajador ajeno = trabajadorEnAfp();
        Empresa otra = new Empresa();
        otra.setId(2L);
        ajeno.setEmpresa(otra);
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(ajeno));

        assertThatThrownBy(() -> trabajadorService.planillasCerradas(7L))
                .isInstanceOf(com.planillapro.backend.shared.exception.AccessDeniedAppException.class);
        verify(detallePlanillaRepository, never()).periodosCerradosDelTrabajador(any());
    }

    private com.planillapro.backend.periodo.PeriodoPlanilla periodo(Long id, String nombre) {
        var p = new com.planillapro.backend.periodo.PeriodoPlanilla();
        p.setId(id);
        p.setNombre(nombre);
        p.setTipo("MENSUAL");
        p.setEstado("CERRADO");
        p.setFechaFin(LocalDate.of(2026, id.intValue() + 9, 28));
        return p;
    }

    @Test
    void darDeBajaYReactivarQuedanEnLaAuditoria() {
        Trabajador existente = trabajadorEnAfp();
        existente.setEstado("ACTIVO");
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));

        trabajadorService.darDeBaja(7L, LocalDate.of(2026, 11, 30));
        verify(auditoria).registrar(any(), isNull(), same(existente), isNull(),
                eq(TrabajadorService.ACCION_BAJA), eq("Cese: 30/11/2026"));

        trabajadorService.reactivar(7L);
        verify(auditoria).registrar(any(), isNull(), same(existente), isNull(),
                eq(TrabajadorService.ACCION_REACTIVAR), eq("Se quitó el cese (30/11/2026)"));
    }

    @Test
    void unaBajaRechazadaNoDejaRegistro() {
        Trabajador existente = trabajadorEnAfp();
        existente.setEstado("INACTIVO");
        when(trabajadorRepository.findById(7L)).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> trabajadorService.darDeBaja(7L, LocalDate.of(2026, 11, 30)))
                .isInstanceOf(BusinessException.class);
        verify(auditoria, never()).registrar(any(), any(), any(), any(), any(), any());
    }

    private TrabajadorRequestDTO request() {
        TrabajadorRequestDTO request = new TrabajadorRequestDTO();
        request.setEmpresaId(1L);
        request.setTipoDocumento("DNI");
        request.setNumeroDocumento("12345678");
        request.setNombres("Ana");
        request.setApellidos("Pérez");
        request.setFechaIngreso(LocalDate.of(2026, 1, 1));
        request.setSueldoBase(new BigDecimal("2000.00"));
        return request;
    }

    private Trabajador trabajadorEnAfp() {
        Trabajador trabajador = new Trabajador();
        trabajador.setId(7L);
        trabajador.setEmpresa(empresa());
        trabajador.setTipoDocumento("DNI");
        trabajador.setNumeroDocumento("12345678");
        trabajador.setFechaIngreso(LocalDate.of(2026, 1, 1));
        trabajador.setSistemaPension("AFP");
        trabajador.setAfp("HABITAT");
        trabajador.setTipoComisionAfp("MIXTA");
        trabajador.setCuspp("123456789012");
        trabajador.setTieneAsignacionFamiliar(true);
        return trabajador;
    }

    private Empresa empresa() {
        Empresa empresa = new Empresa();
        empresa.setId(1L);
        empresa.setRazonSocial("Detalles Textiles SAC");
        return empresa;
    }
}
