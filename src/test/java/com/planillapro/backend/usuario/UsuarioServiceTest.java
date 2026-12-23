package com.planillapro.backend.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.rol.Rol;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.usuario.dto.UsuarioRequestDTO;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import org.mockito.ArgumentCaptor;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.usuario.dto.UsuarioActualizarDTO;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private EmpresaRepository empresaRepository;

    @Mock
    private RolRepository rolRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticatedUserService authenticatedUserService;

    @Mock
    private AuditoriaPlanillaService auditoria;

    private UsuarioService usuarioService;

    @BeforeEach
    void crearServicio() {
        usuarioService = servicio(true);
    }

    private UsuarioService servicio(boolean permitirCrearSuperAdmin) {
        return new UsuarioService(usuarioRepository, empresaRepository, rolRepository, passwordEncoder,
                authenticatedUserService, auditoria, permitirCrearSuperAdmin, List.of("demo@planillapro.pe"), 0);
    }

    // ---------- Gestión de usuarios de la empresa ----------

    private Usuario conectado(Long id) {
        Usuario yo = usuario(id, empresa(1L));
        when(authenticatedUserService.obtenerUsuarioActual()).thenReturn(yo);
        return yo;
    }

    private Usuario guardado(Long id, String rol, String email) {
        Usuario u = usuario(id, empresa(1L));
        u.setRol(rol(rol.equals("ADMIN_EMPRESA") ? 2L : 3L, rol));
        u.setEmail(email);
        u.setEstado("ACTIVO");
        when(usuarioRepository.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    void adminEmpresaNoAsignaRolesSinPermisosDefinidos() {
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L)));
        when(rolRepository.findById(5L)).thenReturn(Optional.of(rol(5L, "LECTURA")));

        assertThatThrownBy(() -> usuarioService.crear(request(1L, 5L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("LECTURA");
    }

    @Test
    void elTopeDeUsuariosPorEmpresaSeRespeta() {
        UsuarioService conTope = new UsuarioService(usuarioRepository, empresaRepository, rolRepository,
                passwordEncoder, authenticatedUserService, auditoria, true, List.of(), 2);
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L)));
        when(rolRepository.findById(3L)).thenReturn(Optional.of(rol(3L, "RRHH")));
        when(usuarioRepository.countByEmpresaId(1L)).thenReturn(2L);

        assertThatThrownBy(() -> conTope.crear(request(1L, 3L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("hasta 2 usuarios");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void nadieSeDesactivaASiMismo() {
        conectado(7L);
        guardado(7L, "ADMIN_EMPRESA", "yo@empresa.com");

        assertThatThrownBy(() -> usuarioService.cambiarEstado(7L, "INACTIVO"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("tu propio usuario");
    }

    @Test
    void nadieSeCambiaSuPropioRol() {
        conectado(7L);
        guardado(7L, "ADMIN_EMPRESA", "yo@empresa.com");
        when(rolRepository.findById(3L)).thenReturn(Optional.of(rol(3L, "RRHH")));

        assertThatThrownBy(() -> usuarioService.actualizar(7L, new UsuarioActualizarDTO(3L, "Ana", "Pérez")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("tu propio rol");
    }

    @Test
    void siempreQuedaUnAdministradorActivo() {
        conectado(7L);
        guardado(8L, "ADMIN_EMPRESA", "otro@empresa.com");
        when(usuarioRepository.countByEmpresaIdAndRolNombreAndEstadoAndIdNot(1L, "ADMIN_EMPRESA", "ACTIVO", 8L))
                .thenReturn(0L);

        assertThatThrownBy(() -> usuarioService.cambiarEstado(8L, "INACTIVO"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("al menos un administrador activo");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void desactivaUnAdministradorSiQuedaOtro() {
        conectado(7L);
        guardado(8L, "ADMIN_EMPRESA", "otro@empresa.com");
        when(usuarioRepository.countByEmpresaIdAndRolNombreAndEstadoAndIdNot(1L, "ADMIN_EMPRESA", "ACTIVO", 8L))
                .thenReturn(1L);
        when(usuarioRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(usuarioService.cambiarEstado(8L, "INACTIVO").getEstado()).isEqualTo("INACTIVO");
        verify(auditoria).registrar(any(), isNull(), isNull(), isNull(), eq("DESACTIVAR_USUARIO"), contains("otro@empresa.com"));
    }

    @Test
    void cambiaElRolDeOtroUsuario() {
        conectado(7L);
        guardado(9L, "RRHH", "rrhh@empresa.com");
        when(rolRepository.findById(4L)).thenReturn(Optional.of(rol(4L, "CONTADOR")));
        when(usuarioRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(usuarioService.actualizar(9L, new UsuarioActualizarDTO(4L, " Luis ", "Rojas")))
                .extracting("rolNombre", "nombres").containsExactly("CONTADOR", "Luis");
        verify(auditoria).registrar(any(), isNull(), isNull(), isNull(), eq("CAMBIAR_ROL_USUARIO"),
                contains("de RRHH a CONTADOR"));
    }

    @Test
    void lasCuentasPublicasDeLaDemoEstanProtegidas() {
        conectado(7L);
        guardado(1L, "ADMIN_EMPRESA", "demo@planillapro.pe");

        assertThatThrownBy(() -> usuarioService.restablecerPassword(1L, "OtraClave123"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("demo");
        assertThatThrownBy(() -> usuarioService.cambiarEstado(1L, "INACTIVO"))
                .isInstanceOf(BusinessException.class);
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void elUsuarioNuevoDebeCambiarSuContrasenaAlIngresar() {
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L)));
        when(rolRepository.findById(3L)).thenReturn(Optional.of(rol(3L, "RRHH")));
        when(usuarioRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        UsuarioRequestDTO r = request(1L, 3L);
        r.setEmail("  ANA@Empresa.com ");

        usuarioService.crear(r);

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(guardado.capture());
        assertThat(guardado.getValue().isDebeCambiarPassword()).isTrue();
        assertThat(guardado.getValue().getEmail()).isEqualTo("ana@empresa.com");
        verify(usuarioRepository).existsByEmail("ana@empresa.com");
    }

    @Test
    void elAltaRechazaUnaContrasenaConElNombreDelUsuario() {
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L)));
        when(rolRepository.findById(3L)).thenReturn(Optional.of(rol(3L, "RRHH")));
        UsuarioRequestDTO r = request(1L, 3L);
        r.setPassword("perez-12345");

        assertThatThrownBy(() -> usuarioService.crear(r)).hasMessageContaining("nombre");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void restableceLaContrasenaCodificada() {
        guardado(9L, "RRHH", "rrhh@empresa.com");
        when(passwordEncoder.encode("NuevaClave2026")).thenReturn("hash");
        when(usuarioRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        usuarioService.restablecerPassword(9L, "NuevaClave2026");

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(captor.capture());
        assertThat(captor.getValue().getPassword()).isEqualTo("hash");
        assertThat(captor.getValue().isDebeCambiarPassword()).isTrue();
        assertThat(captor.getValue().getPasswordCambiadoAt()).as("cierra sus sesiones abiertas").isNotNull();
        ArgumentCaptor<String> descripcion = ArgumentCaptor.forClass(String.class);
        verify(auditoria).registrar(any(), isNull(), isNull(), isNull(), eq("RESTABLECER_PASSWORD"), descripcion.capture());
        assertThat(descripcion.getValue()).doesNotContain("NuevaClave2026");
    }

    @Test
    void noAdministraUsuariosDeOtraEmpresa() {
        guardado(9L, "RRHH", "rrhh@empresa.com");
        doThrow(new AccessDeniedAppException("No tienes acceso")).when(authenticatedUserService).validarAccesoEmpresa(1L);

        assertThatThrownBy(() -> usuarioService.cambiarEstado(9L, "INACTIVO"))
                .isInstanceOf(AccessDeniedAppException.class);
    }

    @Test
    void adminEmpresaNoPuedeCrearUsuarioEnOtraEmpresa() {
        doThrow(new AccessDeniedAppException("sin acceso"))
                .when(authenticatedUserService).validarAccesoEmpresa(2L);

        assertThatThrownBy(() -> usuarioService.crear(request(2L, 3L)))
                .isInstanceOf(AccessDeniedAppException.class);

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void adminEmpresaNoPuedeAsignarRolSuperAdmin() {
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L)));
        when(rolRepository.findById(1L)).thenReturn(Optional.of(rol(1L, "SUPER_ADMIN")));
        when(authenticatedUserService.esSuperAdmin()).thenReturn(false);

        assertThatThrownBy(() -> usuarioService.crear(request(1L, 1L)))
                .isInstanceOf(AccessDeniedAppException.class);

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void superAdminPuedeAsignarRolSuperAdmin() {
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L)));
        when(rolRepository.findById(1L)).thenReturn(Optional.of(rol(1L, "SUPER_ADMIN")));
        when(authenticatedUserService.esSuperAdmin()).thenReturn(true);
        when(usuarioRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(usuarioService.crear(request(1L, 1L)).getRolNombre()).isEqualTo("SUPER_ADMIN");
    }

    @Test
    void enLaDemoNiElSuperAdminCreaOtroSuperAdmin() {
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L)));
        when(rolRepository.findById(1L)).thenReturn(Optional.of(rol(1L, "SUPER_ADMIN")));

        assertThatThrownBy(() -> servicio(false).crear(request(1L, 1L)))
                .isInstanceOf(AccessDeniedAppException.class);

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void listarSoloDevuelveUsuariosDeLaEmpresaActual() {
        when(authenticatedUserService.esSuperAdmin()).thenReturn(false);
        when(authenticatedUserService.obtenerEmpresaIdActual()).thenReturn(1L);
        when(usuarioRepository.findByEmpresaId(1L)).thenReturn(List.of(usuario(10L, empresa(1L))));

        assertThat(usuarioService.listar()).extracting("empresaId").containsOnly(1L);

        verify(usuarioRepository, never()).findAll();
    }

    @Test
    void buscarPorIdDeOtraEmpresaEsRechazado() {
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(usuario(10L, empresa(2L))));
        doThrow(new AccessDeniedAppException("sin acceso"))
                .when(authenticatedUserService).validarAccesoEmpresa(2L);

        assertThatThrownBy(() -> usuarioService.buscarPorId(10L))
                .isInstanceOf(AccessDeniedAppException.class);
    }

    @Test
    void buscarPorIdInexistenteDevuelveNotFound() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> usuarioService.buscarPorId(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private UsuarioRequestDTO request(Long empresaId, Long rolId) {
        UsuarioRequestDTO request = new UsuarioRequestDTO();
        request.setEmpresaId(empresaId);
        request.setRolId(rolId);
        request.setNombres("Ana");
        request.setApellidos("Pérez");
        request.setEmail("ana@empresa.com");
        request.setPassword("secreto123");
        return request;
    }

    private Empresa empresa(Long id) {
        Empresa empresa = new Empresa();
        empresa.setId(id);
        empresa.setRazonSocial("Empresa " + id);
        return empresa;
    }

    private Rol rol(Long id, String nombre) {
        Rol rol = new Rol();
        rol.setId(id);
        rol.setNombre(nombre);
        return rol;
    }

    private Usuario usuario(Long id, Empresa empresa) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setEmpresa(empresa);
        usuario.setRol(rol(3L, "RRHH"));
        return usuario;
    }
}
