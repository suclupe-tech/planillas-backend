package com.planillapro.backend.auth;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.planillapro.backend.auth.dto.LoginRequestDTO;
import com.planillapro.backend.auth.dto.LoginResponseDTO;
import com.planillapro.backend.cuenta.PoliticaPassword;
import com.planillapro.backend.security.jwt.JwtService;
import com.planillapro.backend.security.limite.LimiteLogin;
import com.planillapro.backend.shared.exception.DemasiadosIntentosException;
import com.planillapro.backend.shared.exception.UnauthorizedException;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

@Service
public class AuthService {

    private static final String CREDENCIALES_INVALIDAS = "Credenciales incorrectas";


    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LimiteLogin limiteLogin;
    /** Hash de un texto aleatorio que nadie conoce; solo sirve para igualar tiempos de respuesta. */
    private final String hashFalso;

    public AuthService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LimiteLogin limiteLogin
    ) {
        this.limiteLogin = limiteLogin;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.hashFalso = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public LoginResponseDTO login(LoginRequestDTO request, String ip) {
        String email = Usuario.normalizarEmail(request.getEmail());

        // Bloqueado: no se revisa la contraseña. Si se revisara, el atacante seguiría probando y sabría
        // cuál es la correcta por la respuesta, aunque no pudiera entrar.
        long espera = limiteLogin.segundosDeEspera(ip, email);
        if (espera > 0) {
            throw new DemasiadosIntentosException(espera);
        }
        try {
            LoginResponseDTO respuesta = autenticar(request, email);
            limiteLogin.registrarExito(email);
            return respuesta;
        } catch (UnauthorizedException e) {
            limiteLogin.registrarFallo(ip, email);
            throw e;
        }
    }

    private LoginResponseDTO autenticar(LoginRequestDTO request, String email) {
        // BCrypt lanza una excepción con más de 72 bytes: se responde igual que una clave incorrecta.
        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > PoliticaPassword.MAXIMO_BYTES) {
            throw new UnauthorizedException(CREDENCIALES_INVALIDAS);
        }
        Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);

        // Si el email no existe también se calcula un BCrypt: así el tiempo de respuesta no revela
        // qué emails están registrados.
        boolean passwordValido = passwordEncoder.matches(
                request.getPassword(),
                usuario != null ? usuario.getPassword() : hashFalso
        );
        if (usuario == null) {
            throw new UnauthorizedException(CREDENCIALES_INVALIDAS);
        }

        // Mismo mensaje para cualquier fallo: no revelar qué emails existen ni su estado
        // (tampoco si la empresa está suspendida).
        if (!passwordValido || !"ACTIVO".equals(usuario.getEstado())
                || !"ACTIVA".equals(usuario.getEmpresa().getEstado())) {
            throw new UnauthorizedException(CREDENCIALES_INVALIDAS);
        }

        String token = jwtService.generarToken(usuario);

        LoginResponseDTO response = new LoginResponseDTO();

        response.setUsuarioId(usuario.getId());

        response.setEmpresaId(usuario.getEmpresa().getId());
        response.setEmpresaRazonSocial(usuario.getEmpresa().getRazonSocial());

        response.setRolId(usuario.getRol().getId());
        response.setRolNombre(usuario.getRol().getNombre());

        response.setNombres(usuario.getNombres());
        response.setApellidos(usuario.getApellidos());
        response.setEmail(usuario.getEmail());

        response.setDebeCambiarPassword(usuario.isDebeCambiarPassword());
        response.setToken(token);
        response.setTipoToken("Bearer");

        response.setMensaje("Login correcto");

        return response;
    }
}