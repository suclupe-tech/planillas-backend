package com.planillapro.backend.security.jwt;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepository;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UsuarioRepository usuarioRepository
    ) {
        this.jwtService = jwtService;
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        if (!jwtService.tokenValido(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        String email = jwtService.obtenerEmailDelToken(token);

        if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);

            // Una empresa suspendida corta también las sesiones que ya estaban abiertas,
            // y un cambio de contraseña invalida los tokens emitidos antes.
            if (usuario != null && "ACTIVO".equals(usuario.getEstado())
                    && "ACTIVA".equals(usuario.getEmpresa().getEstado())
                    && !emitidoAntesDelCambio(token, usuario)) {
                if (usuario.isDebeCambiarPassword() && !permitidoSinCambiarPassword(request)) {
                    responderDebeCambiarPassword(response);
                    return;
                }

                String rol = usuario.getRol().getNombre();

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                usuario,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_" + rol))
                        );

                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean emitidoAntesDelCambio(String token, Usuario usuario) {
        if (usuario.getPasswordCambiadoAt() == null) {
            return false;
        }
        Instant cambio = usuario.getPasswordCambiadoAt().atZone(ZoneId.systemDefault()).toInstant()
                .truncatedTo(ChronoUnit.SECONDS);
        return jwtService.emitidoEn(token).isBefore(cambio);
    }

    /** Con la contraseña asignada por otra persona solo se puede cambiarla (y ver los datos de acceso). */
    private static boolean permitidoSinCambiarPassword(HttpServletRequest request) {
        String ruta = request.getRequestURI();
        return ruta.equals("/api/cuenta/password") || ruta.startsWith("/api/auth/");
    }

    private static void responderDebeCambiarPassword(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"status\":403,\"error\":\"DEBE_CAMBIAR_PASSWORD\","
                + "\"message\":\"Debes cambiar tu contraseña antes de continuar\"}");
    }
}