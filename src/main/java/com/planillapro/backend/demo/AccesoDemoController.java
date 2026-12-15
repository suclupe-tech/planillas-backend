package com.planillapro.backend.demo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Credenciales públicas de la demo, para que la pantalla de login las muestre.
 * Solo existe con el perfil demo: en cualquier otro despliegue esta ruta responde 404.
 * Los datos son ficticios y ReinicioDemo los restaura en cada arranque.
 */
@RestController
@Profile("demo")
public class AccesoDemoController {

    private final String email;
    private final String password;

    public AccesoDemoController(@Value("${app.demo.email:demo@planillapro.pe}") String email,
                                @Value("${app.demo.password:}") String password) {
        this.email = email;
        this.password = password;
    }

    @GetMapping("/api/demo/acceso")
    public AccesoDemo acceso() {
        return new AccesoDemo(email, password);
    }

    public record AccesoDemo(String email, String password) {
    }
}
