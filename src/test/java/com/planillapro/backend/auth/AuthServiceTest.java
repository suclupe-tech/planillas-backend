package com.planillapro.backend.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planillapro.backend.auth.dto.LoginRequestDTO;
import com.planillapro.backend.security.jwt.JwtService;
import com.planillapro.backend.security.limite.LimiteLogin;
import com.planillapro.backend.shared.exception.DemasiadosIntentosException;
import com.planillapro.backend.shared.exception.UnauthorizedException;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String IP = "203.0.113.7";

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private LimiteLogin limiteLogin;

    @InjectMocks
    private AuthService authService;

    @Test
    void emailInexistenteDevuelveMismoErrorQueClaveIncorrecta() {
        when(usuarioRepository.findByEmail("nadie@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request("nadie@x.com"), IP))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Credenciales incorrectas");
    }

    @Test
    void claveIncorrectaDevuelveUnauthorized() {
        when(usuarioRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(usuario("ACTIVO")));
        when(passwordEncoder.matches("clave", "hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request("ana@x.com"), IP))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Credenciales incorrectas");
    }

    @Test
    void usuarioInactivoNoRevelaSuEstado() {
        when(usuarioRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(usuario("INACTIVO")));
        when(passwordEncoder.matches("clave", "hash")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(request("ana@x.com"), IP))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Credenciales incorrectas");
    }

    @Test
    void empresaSuspendidaNoPuedeIngresar() {
        Usuario usuario = usuario("ACTIVO");
        Empresa empresa = new Empresa();
        empresa.setEstado("SUSPENDIDA");
        usuario.setEmpresa(empresa);
        when(usuarioRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("clave", "hash")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(request("ana@x.com"), IP))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Credenciales incorrectas");
    }

    @Test
    void emailInexistenteTambienCalculaBcryptParaNoRevelarloPorTiempo() {
        when(usuarioRepository.findByEmail("nadie@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request("nadie@x.com"), IP)).isInstanceOf(UnauthorizedException.class);
        verify(passwordEncoder).matches(eq("clave"), any());
    }

    @Test
    void elEmailSeBuscaNormalizado() {
        when(usuarioRepository.findByEmail("ana@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request("  ANA@X.com "), IP)).isInstanceOf(UnauthorizedException.class);
        verify(usuarioRepository).findByEmail("ana@x.com");
    }

    @Test
    void unaContrasenaDeMasDe72BytesEsIncorrectaSinLlegarABcrypt() {
        LoginRequestDTO larga = request("ana@x.com");
        larga.setPassword("ñ".repeat(40));

        assertThatThrownBy(() -> authService.login(larga, IP))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Credenciales incorrectas");
        verify(passwordEncoder, never()).matches(eq("ñ".repeat(40)), any());
    }

    @Test
    void bloqueadoResponde429SinRevisarLaContrasena() {
        when(limiteLogin.segundosDeEspera(IP, "ana@x.com")).thenReturn(600L);

        assertThatThrownBy(() -> authService.login(request("ANA@x.com"), IP))
                .isInstanceOf(DemasiadosIntentosException.class)
                .hasMessageContaining("10 min");
        verify(usuarioRepository, never()).findByEmail(any());
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void cadaFalloSeCuentaConLaIpYElEmailNormalizado() {
        when(usuarioRepository.findByEmail("nadie@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request(" Nadie@X.com"), IP)).isInstanceOf(UnauthorizedException.class);
        verify(limiteLogin).registrarFallo(IP, "nadie@x.com");
        verify(limiteLogin, never()).registrarExito(any());
    }

    private LoginRequestDTO request(String email) {
        LoginRequestDTO request = new LoginRequestDTO();
        request.setEmail(email);
        request.setPassword("clave");
        return request;
    }

    private Usuario usuario(String estado) {
        Usuario usuario = new Usuario();
        usuario.setPassword("hash");
        usuario.setEstado(estado);
        return usuario;
    }
}
