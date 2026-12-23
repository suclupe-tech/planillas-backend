package com.planillapro.backend.planilla;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.Asistencia;
import com.planillapro.backend.asistencia.AsistenciaRepository;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

/** El trabajo en día de descanso se paga aparte de las horas extra, con sobretasa del 100 %. */
@SpringBootTest
@Transactional
class TrabajoDescansoPlanillaTest {

    @MockitoBean
    private AuthenticatedUserService authenticatedUserService;

    @Autowired private DetallePlanillaService servicio;
    @Autowired private DetallePlanillaRepository detalles;
    @Autowired private EmpresaRepository empresas;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private TrabajadorRepository trabajadores;
    @Autowired private PeriodoPlanillaRepository periodos;
    @Autowired private AsistenciaRepository asistencias;

    private Empresa empresa;

    @BeforeEach
    void empresaFicticia() {
        empresa = new Empresa();
        empresa.setRuc("20999000222");
        empresa.setRazonSocial("DESCANSO SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa = empresas.save(empresa);

        Usuario usuario = new Usuario();
        usuario.setEmpresa(empresa);
        usuario.setRol(roles.findByNombre("SUPER_ADMIN").orElseThrow());
        usuario.setNombres("Prueba");
        usuario.setApellidos("Descanso");
        usuario.setEmail("descanso@planillapro.test");
        usuario.setPassword("x");
        usuario = usuarios.save(usuario);

        when(authenticatedUserService.obtenerRolActual()).thenReturn("SUPER_ADMIN");
        when(authenticatedUserService.obtenerUsuarioActual()).thenReturn(usuario);
        when(authenticatedUserService.obtenerEmpresaIdActual()).thenReturn(empresa.getId());
    }

    @Test
    void conDescansoSustitutorioNoSePagaRecargo() {
        Map<String, DetallePlanilla> porCodigo = generarConDomingo(LocalDate.of(2027, 1, 6));

        assertThat(porCodigo).doesNotContainKey("TRABAJO_DESCANSO");
        assertThat(porCodigo.get("ONP").getMonto()).isEqualByComparingTo("312.00");
    }

    @Test
    void domingoTrabajadoSePagaAlCienPorCientoYPagaAportes() {
        Map<String, DetallePlanilla> porCodigo = generarConDomingo(null);

        // 2400 / 30 / 8 = 10 por hora → 5 h × 10 × 2 = 100.00
        assertThat(porCodigo.get("TRABAJO_DESCANSO").getMonto()).isEqualByComparingTo("100.00");
        assertThat(porCodigo.get("TRABAJO_DESCANSO").getObservacion()).isEqualTo("5 h en día de descanso o feriado al 100%");
        assertThat(porCodigo).doesNotContainKey("HORAS_EXTRA");
        // ONP 13 % y EsSalud 9 % sobre 2400 + 100.
        assertThat(porCodigo.get("ONP").getMonto()).isEqualByComparingTo("325.00");
        assertThat(porCodigo.get("ESSALUD").getMonto()).isEqualByComparingTo("225.00");
    }

    @Test
    void personalDeDireccionNoCobraRecargoPorTrabajarSuDescansoSemanal() {
        Map<String, DetallePlanilla> porCodigo = generar(LocalDate.of(2027, 1, 10), null, "DIRECCION");

        assertThat(porCodigo).doesNotContainKey("TRABAJO_DESCANSO");
        assertThat(porCodigo.get("ONP").getMonto()).isEqualByComparingTo("312.00");
    }

    @Test
    void laExcepcionNoAlcanzaALosFeriados() {
        // Viernes 01/01/2027 (Año Nuevo): el art. 5 solo habla del descanso semanal; el feriado se paga al 100 %.
        Map<String, DetallePlanilla> porCodigo = generar(LocalDate.of(2027, 1, 1), null, "DIRECCION");

        assertThat(porCodigo.get("TRABAJO_DESCANSO").getMonto()).isEqualByComparingTo("100.00");
    }

    @Test
    void sinExclusionLasHorasExtraSePagan() {
        Map<String, DetallePlanilla> normal = generar(LocalDate.of(2027, 1, 13), null, null, null, "3");
        assertThat(normal.get("HORAS_EXTRA").getMonto()).isPositive();
    }

    @Test
    void sinHorasExtraSiEstaFueraDeLaJornadaMaxima() {
        Map<String, DetallePlanilla> porCodigo = generar(LocalDate.of(2027, 1, 13), null, null, "DIRECCION", "3");

        assertThat(porCodigo).doesNotContainKey("HORAS_EXTRA");
        assertThat(porCodigo.get("ONP").getMonto()).isEqualByComparingTo("312.00");
    }

    private Map<String, DetallePlanilla> generarConDomingo(LocalDate sustitutorio) {
        return generar(LocalDate.of(2027, 1, 10), sustitutorio, null);
    }

    private Map<String, DetallePlanilla> generar(LocalDate fechaTrabajada, LocalDate sustitutorio, String excepcion) {
        return generar(fechaTrabajada, sustitutorio, excepcion, null, null);
    }

    /** Con horasExtra != null registra un día laborable con esas horas extra en vez de un día de descanso. */
    private Map<String, DetallePlanilla> generar(LocalDate fechaTrabajada, LocalDate sustitutorio, String excepcion,
                                                 String exclusionJornada, String horasExtra) {
        Trabajador t = new Trabajador();
        t.setEmpresa(empresa);
        t.setTipoDocumento("DNI");
        t.setNumeroDocumento("70000009");
        t.setApellidos("Prueba Descanso");
        t.setNombres("Luis");
        t.setSueldoBase(new BigDecimal("2400"));
        t.setFechaIngreso(LocalDate.of(2024, 1, 1));
        t.setExcepcionDescanso(excepcion);
        t.setExclusionJornada(exclusionJornada);
        t = trabajadores.save(t);

        // Domingo 10/01/2027: 5 h en su día de descanso, sin horas extra.
        Asistencia a = new Asistencia();
        a.setEmpresaId(empresa.getId());
        a.setTrabajadorId(t.getId());
        a.setFecha(fechaTrabajada);
        if (horasExtra == null) {
            a.setHorasTrabajadas(new BigDecimal("5"));
            a.setHorasExtra(BigDecimal.ZERO);
            a.setHorasDescanso(new BigDecimal("5"));
        } else {
            a.setHorasTrabajadas(new BigDecimal("8").add(new BigDecimal(horasExtra)));
            a.setHorasExtra(new BigDecimal(horasExtra));
            a.setHorasDescanso(BigDecimal.ZERO);
        }
        a.setEstado("ASISTIO");
        a.setFechaDescansoSustitutorio(sustitutorio);
        asistencias.save(a);

        PeriodoPlanilla enero = new PeriodoPlanilla();
        enero.setEmpresa(empresa);
        enero.setNombre("Mensual 2027-1");
        enero.setTipo("MENSUAL");
        enero.setFechaInicio(LocalDate.of(2027, 1, 1));
        enero.setFechaFin(LocalDate.of(2027, 1, 31));
        enero = periodos.save(enero);

        servicio.generarPlanillaPeriodo(enero.getId());

        return detalles.findByPeriodoPlanillaId(enero.getId()).stream()
                .collect(Collectors.toMap(d -> d.getConceptoPlanilla().getCodigo(), d -> d));
    }
}
