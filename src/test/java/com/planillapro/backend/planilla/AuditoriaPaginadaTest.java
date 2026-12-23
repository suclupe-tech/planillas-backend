package com.planillapro.backend.planilla;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.dto.FiltroAuditoria;
import com.planillapro.backend.planilla.dto.PaginaAuditoriaDTO;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

/** La auditoría se filtra y pagina en la base de datos, siempre dentro de la empresa del usuario. */
@SpringBootTest
@Transactional
class AuditoriaPaginadaTest {

    @MockitoBean
    private AuthenticatedUserService authenticatedUserService;

    @Autowired private AuditoriaPlanillaService servicio;
    @Autowired private EmpresaRepository empresas;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private TrabajadorRepository trabajadores;
    @Autowired private PeriodoPlanillaRepository periodos;
    @Autowired private JdbcTemplate jdbc;

    private Empresa empresa;
    private Usuario ana;
    private Usuario luis;
    private PeriodoPlanilla enero;
    private Trabajador jose;

    @BeforeEach
    void datos() {
        empresa = empresa("20999000333", "AUDITADA SAC");
        ana = usuario(empresa, "Ana", "Núñez", "ana@auditoria.test");
        luis = usuario(empresa, "Luis", "Rojas", "luis@auditoria.test");

        enero = new PeriodoPlanilla();
        enero.setEmpresa(empresa);
        enero.setNombre("Planilla Enero 2027");
        enero.setTipo("MENSUAL");
        enero.setFechaInicio(LocalDate.of(2027, 1, 1));
        enero.setFechaFin(LocalDate.of(2027, 1, 31));
        enero = periodos.save(enero);

        jose = new Trabajador();
        jose.setEmpresa(empresa);
        jose.setTipoDocumento("DNI");
        jose.setNumeroDocumento("40000123");
        jose.setNombres("José");
        jose.setApellidos("Peña Ruiz");
        jose.setFechaIngreso(LocalDate.of(2025, 1, 1));
        jose.setSueldoBase(new BigDecimal("1500"));
        jose = trabajadores.save(jose);

        // 45 cálculos de Ana, una gratificación, 2 acciones de Luis y una de otra empresa.
        como(ana);
        for (int i = 0; i < 45; i++) {
            servicio.registrar(empresa, enero, null, null, "GENERAR_PLANILLA", "Cálculo número " + i);
        }
        servicio.registrar(empresa, enero, jose, null, "DESCARGAR_BOLETA_PDF", "Se descargó la boleta de José");
        como(luis);
        servicio.registrar(empresa, null, null, null, "CREAR_USUARIO", "Se creó el usuario Marta (marta@x.pe)");
        servicio.registrar(empresa, null, null, null, "RESTABLECER_PASSWORD", "Se asignó una contraseña nueva a Marta");

        Empresa otra = empresa("20999000444", "OTRA SAC");
        Usuario intruso = usuario(otra, "Otro", "Usuario", "otro@auditoria.test");
        como(intruso);
        servicio.registrar(otra, null, null, null, "CREAR_USUARIO", "Registro de otra empresa con José");

        como(ana);
    }

    @Test
    void paginaDelMasRecienteAlMasAntiguo() {
        PaginaAuditoriaDTO primera = servicio.pagina(FiltroAuditoria.vacio(), 0, 20);
        assertThat(primera.totalElementos()).isEqualTo(48);
        assertThat(primera.contenido()).hasSize(20);
        assertThat(primera.hayMas()).isTrue();
        assertThat(primera.contenido().get(0).getAccion()).isEqualTo("RESTABLECER_PASSWORD");

        PaginaAuditoriaDTO ultima = servicio.pagina(FiltroAuditoria.vacio(), 2, 20);
        assertThat(ultima.contenido()).hasSize(8);
        assertThat(ultima.hayMas()).isFalse();
        assertThat(ultima.contenido().get(7).getDescripcion()).isEqualTo("Cálculo número 0");
    }

    @Test
    void filtraPorCategoriaUsuarioYPeriodo() {
        assertThat(servicio.pagina(filtro("accesos", null, null, null), 0, 40).totalElementos()).isEqualTo(2);
        assertThat(servicio.pagina(filtro(null, luis.getId(), null, null), 0, 40).totalElementos()).isEqualTo(2);
        assertThat(servicio.pagina(filtro("descarga", ana.getId(), enero.getId(), null), 0, 40).totalElementos())
                .isEqualTo(1);
    }

    @Test
    void buscaSinTildesEnDescripcionTrabajadorDocumentoYUsuario() {
        assertThat(total("calculo numero 44")).isEqualTo(1);  // descripción, sin tilde
        assertThat(total("PEÑA")).isEqualTo(1);               // apellido del trabajador
        assertThat(total("40000123")).isEqualTo(1);           // DNI
        assertThat(total("luis rojas")).isEqualTo(2);         // quien hizo la acción
        assertThat(total("nunez")).isEqualTo(46);             // Ana Núñez, escrito sin tilde
        assertThat(total("%")).isEqualTo(48);                 // el comodín no rompe la búsqueda
    }

    @Test
    void filtraPorRangoDeFechas() {
        jdbc.update("UPDATE auditoria_planilla SET fecha_hora = '2026-01-15 10:00' WHERE usuario_id = ?", luis.getId());

        assertThat(servicio.pagina(new FiltroAuditoria(null, null, null, null,
                LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 15)), 0, 40).totalElementos()).isEqualTo(2);
        assertThat(servicio.pagina(new FiltroAuditoria(null, null, null, null,
                LocalDate.of(2026, 1, 16), null), 0, 40).totalElementos()).isEqualTo(46);
    }

    @Test
    void opcionesCuentanPorCategoriaSoloDeLaEmpresa() {
        var opciones = servicio.opciones();
        assertThat(opciones.total()).isEqualTo(48);
        assertThat(opciones.porCategoria())
                .containsEntry("calculo", 45L).containsEntry("descarga", 1L)
                .containsEntry("accesos", 2L).containsEntry("manual", 0L);
        assertThat(opciones.usuarios()).extracting("nombre").containsExactly("Ana Núñez", "Luis Rojas");
        assertThat(opciones.periodos()).extracting("nombre").containsExactly("Planilla Enero 2027");
    }

    @Test
    void elCsvRespetaLosFiltrosYNoEjecutaFormulas() {
        como(luis);
        servicio.registrar(empresa, null, null, null, "CREAR_USUARIO", "=HYPERLINK(\"http://x\")");
        como(ana);

        String csv = new String(servicio.csv(filtro("accesos", null, null, null)), StandardCharsets.UTF_8);
        String[] filas = csv.split("\r\n");
        assertThat(filas).hasSize(4);
        assertThat(filas[0]).startsWith("\uFEFFFecha y hora;Usuario");
        assertThat(csv).contains("\"'=HYPERLINK(\"\"http://x\"\")\"").contains("Cambió una contraseña");
    }

    @Test
    void rechazaTamanosYCategoriasInvalidas() {
        assertThatThrownBy(() -> servicio.pagina(FiltroAuditoria.vacio(), 0, 500)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> servicio.pagina(filtro("inventada", null, null, null), 0, 40))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rrhhYContadorNoVenLosAccesos() {
        for (String rol : List.of("RRHH", "CONTADOR")) {
            comoRol(ana, rol);

            assertThat(servicio.pagina(FiltroAuditoria.vacio(), 0, 100).totalElementos()).isEqualTo(46);
            assertThat(servicio.pagina(FiltroAuditoria.vacio(), 0, 100).contenido())
                    .extracting("accion").doesNotContain("CREAR_USUARIO", "RESTABLECER_PASSWORD");
            assertThatThrownBy(() -> servicio.pagina(filtro("accesos", null, null, null), 0, 40))
                    .isInstanceOf(AccessDeniedAppException.class);
            assertThatThrownBy(() -> servicio.csv(filtro("accesos", null, null, null)))
                    .isInstanceOf(AccessDeniedAppException.class);
            assertThat(new String(servicio.csv(FiltroAuditoria.vacio()), StandardCharsets.UTF_8))
                    .doesNotContain("Marta");
            // Buscar por quien hizo la acción tampoco los revela.
            assertThat(servicio.pagina(filtro(null, luis.getId(), null, null), 0, 40).totalElementos()).isZero();
            assertThat(total("marta")).isZero();

            var opciones = servicio.opciones();
            assertThat(opciones.total()).isEqualTo(46);
            assertThat(opciones.porCategoria()).doesNotContainKey("accesos");
            assertThat(opciones.usuarios()).extracting("nombre").containsExactly("Ana Núñez");
        }
    }

    @Test
    void elAdministradorSiVeLosAccesos() {
        comoRol(ana, "ADMIN_EMPRESA");
        assertThat(servicio.pagina(filtro("accesos", null, null, null), 0, 40).totalElementos()).isEqualTo(2);
        assertThat(servicio.opciones().porCategoria()).containsEntry("accesos", 2L);
    }

    private long total(String q) {
        return servicio.pagina(filtro(null, null, null, q), 0, 40).totalElementos();
    }

    private static FiltroAuditoria filtro(String categoria, Long usuarioId, Long periodoId, String q) {
        return new FiltroAuditoria(categoria, usuarioId, periodoId, q, null, null);
    }

    private void como(Usuario u) {
        comoRol(u, u.getRol().getNombre());
    }

    private void comoRol(Usuario u, String rol) {
        when(authenticatedUserService.obtenerUsuarioActual()).thenReturn(u);
        when(authenticatedUserService.obtenerEmpresaIdActual()).thenReturn(u.getEmpresa().getId());
        when(authenticatedUserService.obtenerRolActual()).thenReturn(rol);
    }

    private Empresa empresa(String ruc, String razon) {
        Empresa e = new Empresa();
        e.setRuc(ruc);
        e.setRazonSocial(razon);
        e.setRegimenLaboral("GENERAL");
        return empresas.save(e);
    }

    private Usuario usuario(Empresa e, String nombres, String apellidos, String email) {
        Usuario u = new Usuario();
        u.setEmpresa(e);
        u.setRol(roles.findByNombre("ADMIN_EMPRESA").orElseThrow());
        u.setNombres(nombres);
        u.setApellidos(apellidos);
        u.setEmail(email);
        u.setPassword("x");
        return usuarios.save(u);
    }
}
