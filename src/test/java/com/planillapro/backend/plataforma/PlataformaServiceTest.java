package com.planillapro.backend.plataforma;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.plataforma.dto.AltaEmpresaRequestDTO;
import com.planillapro.backend.plataforma.dto.EmpresaClienteDTO;
import com.planillapro.backend.plataforma.dto.ResumenPlataformaDTO;
import com.planillapro.backend.rol.Rol;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import com.planillapro.backend.suscripcion.Suscripcion;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlataformaServiceTest {

    private static final String RUC_PROTEGIDO = "20999888777";
    private static final Suscripcion SUSCRIPCION = new Suscripcion(
            Clock.fixed(Instant.parse("2027-01-15T17:00:00Z"), ZoneOffset.UTC), 7, 5, 30);

    @Mock private EmpresaRepository empresaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private TrabajadorRepository trabajadorRepository;
    @Mock private RolRepository rolRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticatedUserService authenticatedUserService;

    private PlataformaService servicio(int maxEmpresas) {
        when(authenticatedUserService.obtenerEmpresaIdActual()).thenReturn(99L);
        when(empresaRepository.save(any())).thenAnswer(i -> {
            Empresa e = i.getArgument(0);
            if (e.getId() == null) {
                e.setId(5L);
            }
            return e;
        });
        return new PlataformaService(empresaRepository, usuarioRepository, trabajadorRepository, rolRepository,
                passwordEncoder, authenticatedUserService, SUSCRIPCION, maxEmpresas, List.of(RUC_PROTEGIDO));
    }

    @Test
    void listarExcluyeLaEmpresaDeLaPlataformaYMarcaLasProtegidas() {
        PlataformaService servicio = servicio(0);
        when(empresaRepository.findAll()).thenReturn(List.of(
                empresa(1L, RUC_PROTEGIDO), empresa(99L, "20999888700"), empresa(2L, "20111111111")));
        when(trabajadorRepository.countByEmpresaIdAndEstado(1L, "ACTIVO")).thenReturn(6L);

        ResumenPlataformaDTO resumen = servicio.listar();

        assertThat(resumen.maxEmpresas()).isNull();
        assertThat(resumen.empresas()).extracting("id").containsExactly(2L, 1L);
        assertThat(resumen.empresas().get(1).protegida()).isTrue();
        assertThat(resumen.empresas().get(1).trabajadoresActivos()).isEqualTo(6L);
    }

    @Test
    void crearGuardaLaEmpresaYSuAdministrador() {
        PlataformaService servicio = servicio(0);
        when(rolRepository.findByNombre("ADMIN_EMPRESA")).thenReturn(Optional.of(rol("ADMIN_EMPRESA")));
        when(passwordEncoder.encode("ClaveInicial1")).thenReturn("hash");

        assertThat(servicio.crear(alta()).razonSocial()).isEqualTo("NUEVA EMPRESA S.A.C.");

        ArgumentCaptor<Usuario> admin = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(admin.capture());
        assertThat(admin.getValue().getRol().getNombre()).isEqualTo("ADMIN_EMPRESA");
        assertThat(admin.getValue().getPassword()).isEqualTo("hash");
        assertThat(admin.getValue().getEmpresa().getId()).isEqualTo(5L);
        assertThat(admin.getValue().getEstado()).isEqualTo("ACTIVO");
        assertThat(admin.getValue().isDebeCambiarPassword()).as("el operador conoce su clave inicial").isTrue();
        assertThat(admin.getValue().getEmpresa().getPagadoHasta()).as("30 días de prueba")
                .isEqualTo(LocalDate.parse("2027-02-14"));
    }

    @Test
    void crearAplicaLaPoliticaDeContrasenaAntesDeGuardarNada() {
        PlataformaService servicio = servicio(0);
        AltaEmpresaRequestDTO debil = new AltaEmpresaRequestDTO("20555555555", "NUEVA EMPRESA S.A.C.", "", "GENERAL",
                "Rosa", "Pérez", "admin@nueva.pe", "rosa-2026-abc");

        assertThatThrownBy(() -> servicio.crear(debil)).hasMessageContaining("nombre");
        verify(empresaRepository, never()).save(any());
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void crearRespetaElTopeDeEmpresas() {
        PlataformaService servicio = servicio(2);
        when(empresaRepository.count()).thenReturn(3L); // la plataforma + 2 clientes

        assertThatThrownBy(() -> servicio.crear(alta()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("hasta 2 empresas");
        verify(empresaRepository, never()).save(any());
    }

    @Test
    void crearRechazaUnEmailDeAdministradorRepetidoSinGuardarLaEmpresa() {
        PlataformaService servicio = servicio(0);
        when(usuarioRepository.existsByEmail("admin@nueva.pe")).thenReturn(true);

        assertThatThrownBy(() -> servicio.crear(alta()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("admin@nueva.pe");
        verify(empresaRepository, never()).save(any());
    }

    @Test
    void noSuspendeLaPlataformaNiUnaEmpresaProtegida() {
        PlataformaService servicio = servicio(0);
        when(empresaRepository.findById(99L)).thenReturn(Optional.of(empresa(99L, "20999888700")));
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L, RUC_PROTEGIDO)));

        assertThatThrownBy(() -> servicio.cambiarEstado(99L, "SUSPENDIDA")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> servicio.cambiarEstado(1L, "SUSPENDIDA"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("protegida");
        verify(empresaRepository, never()).save(any());
    }

    @Test
    void suspendeYReactivaUnaEmpresaCliente() {
        PlataformaService servicio = servicio(0);
        when(empresaRepository.findById(2L)).thenReturn(Optional.of(empresa(2L, "20111111111")));

        assertThat(servicio.cambiarEstado(2L, "SUSPENDIDA").estado()).isEqualTo("SUSPENDIDA");
        assertThat(servicio.cambiarEstado(2L, "ACTIVA").estado()).isEqualTo("ACTIVA");
    }

    @Test
    void registrarUnPagoMueveLaFechaYRecalculaElEstado() {
        PlataformaService servicio = servicio(0);
        when(empresaRepository.findById(2L)).thenReturn(Optional.of(empresa(2L, "20111111111")));

        EmpresaClienteDTO vencida = servicio.registrarPago(2L, LocalDate.parse("2027-01-01"));
        assertThat(vencida.estadoSuscripcion()).isEqualTo("SOLO_LECTURA");

        EmpresaClienteDTO pagada = servicio.registrarPago(2L, LocalDate.parse("2027-02-15"));
        assertThat(pagada.pagadoHasta()).isEqualTo(LocalDate.parse("2027-02-15"));
        assertThat(pagada.estadoSuscripcion()).isEqualTo("AL_DIA");

        assertThat(servicio.registrarPago(2L, null).estadoSuscripcion()).isEqualTo("SIN_CONTROL");
    }

    @Test
    void laPlataformaYLaDemoNoTienenControlDePago() {
        PlataformaService servicio = servicio(0);
        when(empresaRepository.findById(99L)).thenReturn(Optional.of(empresa(99L, "20999888700")));
        when(empresaRepository.findById(1L)).thenReturn(Optional.of(empresa(1L, RUC_PROTEGIDO)));

        assertThatThrownBy(() -> servicio.registrarPago(99L, LocalDate.parse("2027-01-01")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> servicio.registrarPago(1L, LocalDate.parse("2027-01-01")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("protegida");
        verify(empresaRepository, never()).save(any());
    }

    private AltaEmpresaRequestDTO alta() {
        return new AltaEmpresaRequestDTO("20555555555", "NUEVA EMPRESA S.A.C.", "", "GENERAL",
                "Rosa", "Pérez", "admin@nueva.pe", "ClaveInicial1");
    }

    private Empresa empresa(Long id, String ruc) {
        Empresa e = new Empresa();
        e.setId(id);
        e.setRuc(ruc);
        e.setRazonSocial("EMPRESA " + id);
        e.setEstado("ACTIVA");
        return e;
    }

    private Rol rol(String nombre) {
        Rol r = new Rol();
        r.setNombre(nombre);
        return r;
    }
}
