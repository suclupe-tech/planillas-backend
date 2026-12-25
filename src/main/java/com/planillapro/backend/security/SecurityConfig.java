package com.planillapro.backend.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.planillapro.backend.security.jwt.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.security.config.Customizer;

import java.util.List;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RespuestasSeguridad respuestasSeguridad;
    private final List<String> allowedOrigins;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            RespuestasSeguridad respuestasSeguridad,
            @Value("${app.cors.allowed-origins}") List<String> allowedOrigins
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.respuestasSeguridad = respuestasSeguridad;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(respuestasSeguridad)
                        .accessDeniedHandler(respuestasSeguridad)
                )
                .authorizeHttpRequests(auth -> auth
                        // El reenvío interno a /error (p. ej. un 404) no es una petición nueva del usuario.
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/auth/login").permitAll()
                        .requestMatchers("/api/health").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/demo/acceso").permitAll()
                        .requestMatchers("/api/cumpleanos/**").hasAnyRole("ADMIN_EMPRESA", "RRHH")

                        .requestMatchers("/api/plataforma/**").hasRole("SUPER_ADMIN")
                        .requestMatchers("/api/usuarios/**").hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA")
                        .requestMatchers("/api/empresas/*/feriados", "/api/empresas/*/feriados/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA")
                        .requestMatchers(HttpMethod.POST, "/api/empresas/**").hasRole("SUPER_ADMIN")
                        .requestMatchers("/api/empresas/**").hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA")
                        .requestMatchers("/api/trabajadores/**").hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")

                        .requestMatchers("/api/asistencias/**").hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")

                        .requestMatchers(HttpMethod.GET, "/api/dashboard/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH", "CONTADOR")
                        .requestMatchers("/api/roles/**").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/cuenta/password").authenticated()

                        // Los parámetros legales son globales (no por empresa): solo SUPER_ADMIN los modifica.
                        .requestMatchers(HttpMethod.POST, "/api/parametros-legales/**").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/parametros-legales/**").authenticated()

                        .requestMatchers(HttpMethod.GET, "/api/conceptos-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH", "CONTADOR")

                        // Conceptos propios de la empresa (los del sistema no se modifican).
                        .requestMatchers(HttpMethod.POST, "/api/conceptos-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")
                        .requestMatchers(HttpMethod.PUT, "/api/conceptos-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")
                        .requestMatchers(HttpMethod.PATCH, "/api/conceptos-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")

                        .requestMatchers(HttpMethod.GET, "/api/periodos-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH", "CONTADOR")

                        .requestMatchers(HttpMethod.POST, "/api/periodos-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")

                        .requestMatchers(HttpMethod.PATCH, "/api/periodos-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")

                        .requestMatchers(HttpMethod.GET, "/api/detalles-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH", "CONTADOR")

                        .requestMatchers(HttpMethod.GET, "/api/auditoria-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH", "CONTADOR")

                        .requestMatchers(HttpMethod.POST, "/api/detalles-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")

                        .requestMatchers(HttpMethod.PUT, "/api/detalles-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")

                        .requestMatchers(HttpMethod.DELETE, "/api/detalles-planilla/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH")

                        .anyRequest().authenticated()
                )
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);

        return source;
    }
}