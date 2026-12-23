package com.planillapro.backend.cuenta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planillapro.backend.cuenta.dto.CambiarPasswordDTO;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.security.jwt.JwtService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CuentaServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticatedUserService authenticatedUserService;
    @Mock private AuditoriaPlanillaService auditoria;
    @Mock private JwtService jwtService;

    private final LimiteIntentos limite = new LimiteIntentos();
    private CuentaService servicio;
    private Usuario ana;

    @BeforeEach
    void preparar() {
        servicio = new CuentaService(usuarioRepository, passwordEncoder, authenticatedUserService, auditoria,
                jwtService, limite, List.of("demo@planillapro.pe"));
        ana = new Usuario();
        ana.setId(7L);
        ana.setEmpresa(new Empresa());
        ana.setNombres("Ana");
        ana.setApellidos("Pérez");
        ana.setEmail("ana@empresa.pe");
        ana.setPassword("hash-actual");
        ana.setDebeCambiarPassword(true);
        when(authenticatedUserService.obtenerUsuarioActual()).thenReturn(ana);
        when(usuarioRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(ana));
        when(passwordEncoder.matches("ClaveActual-2026", "hash-actual")).thenReturn(true);
        when(passwordEncoder.encode("Girasol-Rojo-48")).thenReturn("hash-nuevo");
        when(usuarioRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(jwtService.generarToken(any())).thenReturn("token-nuevo");
    }

    @Test
    void cambiaLaContrasenaCierraSesionesYAudita() {
        var respuesta = servicio.cambiarPassword(new CambiarPasswordDTO("ClaveActual-2026", "Girasol-Rojo-48"));

        assertThat(respuesta.token()).isEqualTo("token-nuevo");
        assertThat(ana.getPassword()).isEqualTo("hash-nuevo");
        assertThat(ana.isDebeCambiarPassword()).isFalse();
        assertThat(ana.getPasswordCambiadoAt()).isNotNull();
        verify(auditoria).registrar(any(), isNull(), isNull(), isNull(), eq("CAMBIAR_MI_PASSWORD"), contains("ana@empresa.pe"));
        verify(auditoria, never()).registrar(any(), any(), any(), any(), anyString(), contains("Girasol"));
    }

    @Test
    void sinLaContrasenaActualNoCambiaNada() {
        assertThatThrownBy(() -> servicio.cambiarPassword(new CambiarPasswordDTO("adivinando123", "Girasol-Rojo-48")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("actual no es correcta");
        assertThat(ana.getPassword()).isEqualTo("hash-actual");
        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void trasCincoFallosBloqueaAunqueLaSextaSeaCorrecta() {
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> servicio.cambiarPassword(new CambiarPasswordDTO("adivinando" + 1, "Girasol-Rojo-48")))
                    .hasMessageContaining("actual no es correcta");
        }
        assertThatThrownBy(() -> servicio.cambiarPassword(new CambiarPasswordDTO("ClaveActual-2026", "Girasol-Rojo-48")))
                .hasMessageContaining("Demasiados intentos");
        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void unaActualDeMasDe72BytesEsIncorrectaNoUnError500() {
        assertThatThrownBy(() -> servicio.cambiarPassword(new CambiarPasswordDTO("x".repeat(150), "Girasol-Rojo-48")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("actual no es correcta");
        verify(passwordEncoder, never()).matches(eq("x".repeat(150)), anyString());
    }

    @Test
    void laNuevaDebeSerDistintaYCumplirLaPolitica() {
        assertThatThrownBy(() -> servicio.cambiarPassword(new CambiarPasswordDTO("ClaveActual-2026", "ClaveActual-2026")))
                .hasMessageContaining("distinta");
        assertThatThrownBy(() -> servicio.cambiarPassword(new CambiarPasswordDTO("ClaveActual-2026", "corta1")))
                .hasMessageContaining("al menos 10");
        assertThatThrownBy(() -> servicio.cambiarPassword(new CambiarPasswordDTO("ClaveActual-2026", "perez-2026-xyz")))
                .hasMessageContaining("nombre");
        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void laCuentaPublicaDeLaDemoNoSeCambia() {
        ana.setEmail("demo@planillapro.pe");
        assertThatThrownBy(() -> servicio.cambiarPassword(new CambiarPasswordDTO("ClaveActual-2026", "Girasol-Rojo-48")))
                .hasMessageContaining("cuenta pública");
        verify(usuarioRepository, never()).saveAndFlush(any());
    }
}
