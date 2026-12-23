package com.planillapro.backend.demo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Credenciales públicas de la demo, para que la pantalla de login las muestre.
 * Solo existe con el perfil demo: en cualquier otro despliegue esta ruta responde 404.
 * Los datos son ficticios y ReinicioDemo los restaura en cada arranque.
 * Mientras los datos se cargan responde 503, para que nadie intente entrar antes de tiempo.
 */
@RestController
@Profile("demo")
public class AccesoDemoController {

    private final EstadoDemo estado;
    private final String email;
    private final String emailPlataforma;
    private final String password;

    public AccesoDemoController(EstadoDemo estado,
                                @Value("${app.demo.email:demo@planillapro.pe}") String email,
                                @Value("${app.demo.email-plataforma:plataforma@planillapro.pe}") String emailPlataforma,
                                @Value("${app.demo.password:}") String password) {
        this.estado = estado;
        this.email = email;
        this.emailPlataforma = emailPlataforma;
        this.password = password;
    }

    @GetMapping("/api/demo/acceso")
    public ResponseEntity<AccesoDemo> acceso() {
        if (!estado.estaLista()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, "3")
                    .build();
        }
        return ResponseEntity.ok(new AccesoDemo(email, password, emailPlataforma));
    }

    /** emailPlataforma: el operador del SaaS (SUPER_ADMIN), con la misma contraseña. */
    public record AccesoDemo(String email, String password, String emailPlataforma) {
    }
}
