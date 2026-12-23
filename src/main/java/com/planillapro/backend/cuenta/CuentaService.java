package com.planillapro.backend.cuenta;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.cuenta.dto.CambiarPasswordDTO;
import com.planillapro.backend.cuenta.dto.PasswordCambiadaDTO;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.security.jwt.JwtService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

/** Acciones que cada usuario hace sobre su propia cuenta. */
@Service
public class CuentaService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticatedUserService authenticatedUserService;
    private final AuditoriaPlanillaService auditoria;
    private final JwtService jwtService;
    private final LimiteIntentos limiteIntentos;
    private final List<String> emailsProtegidos;

    public CuentaService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            AuthenticatedUserService authenticatedUserService,
            AuditoriaPlanillaService auditoria,
            JwtService jwtService,
            LimiteIntentos limiteIntentos,
            @Value("${app.usuarios.protegidos:}") List<String> emailsProtegidos
    ) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticatedUserService = authenticatedUserService;
        this.auditoria = auditoria;
        this.jwtService = jwtService;
        this.limiteIntentos = limiteIntentos;
        this.emailsProtegidos = emailsProtegidos;
    }

    /**
     * Cambia la contraseña del usuario conectado. Exige la actual (una sesión olvidada abierta no basta),
     * aplica la política, cierra las demás sesiones y devuelve un token nuevo para esta.
     */
    @Transactional
    public PasswordCambiadaDTO cambiarPassword(CambiarPasswordDTO request) {
        Long id = authenticatedUserService.obtenerUsuarioActual().getId();
        // Se relee de la base de datos con bloqueo: dos cambios simultáneos no se pisan.
        Usuario usuario = usuarioRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        if (emailsProtegidos.stream().anyMatch(e -> e.equalsIgnoreCase(usuario.getEmail()))) {
            throw new BusinessException("Es una cuenta pública de la demo: su contraseña no se puede cambiar."
                    + " Crea tu propio usuario en Usuarios y accesos para probar esta opción");
        }
        if (limiteIntentos.bloqueado(id)) {
            throw new BusinessException("Demasiados intentos con una contraseña actual incorrecta."
                    + " Espera 15 minutos y vuelve a intentarlo");
        }
        if (!coincide(request.passwordActual(), usuario.getPassword())) {
            limiteIntentos.registrarFallo(id);
            throw new BusinessException("La contraseña actual no es correcta");
        }
        limiteIntentos.limpiar(id);

        if (request.passwordNueva().equals(request.passwordActual())
                || passwordEncoder.matches(request.passwordNueva(), usuario.getPassword())) {
            throw new BusinessException("La contraseña nueva debe ser distinta de la actual");
        }
        PoliticaPassword.validar(request.passwordNueva(),
                usuario.getEmail(), usuario.getNombres(), usuario.getApellidos());

        usuario.setPassword(passwordEncoder.encode(request.passwordNueva()));
        usuario.setDebeCambiarPassword(false);
        usuario.setPasswordCambiadoAt(LocalDateTime.now());
        Usuario guardado = usuarioRepository.saveAndFlush(usuario);

        auditoria.registrar(guardado.getEmpresa(), null, null, null, "CAMBIAR_MI_PASSWORD",
                guardado.getNombres() + " " + guardado.getApellidos() + " (" + guardado.getEmail()
                        + ") cambió su contraseña. Se cerraron sus otras sesiones");

        return new PasswordCambiadaDTO(jwtService.generarToken(guardado), "Bearer",
                "Contraseña actualizada. Se cerraron tus sesiones en otros dispositivos");
    }

    /** BCrypt rechaza más de 72 bytes con una excepción: se trata como contraseña incorrecta. */
    private boolean coincide(String password, String hash) {
        return password.getBytes(StandardCharsets.UTF_8).length <= PoliticaPassword.MAXIMO_BYTES
                && passwordEncoder.matches(password, hash);
    }
}
