package com.planillapro.backend.correo;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Envía correos con la API HTTPS de Brevo (no SMTP: los servicios gratuitos de Render no abren puertos SMTP).
 * Sin BREVO_API_KEY o sin remitente queda inactivo y no envía nada.
 * El remitente debe estar verificado en Brevo (Senders, domains & dedicated IPs).
 */
@Component
public class CorreoBrevo implements Correo {

    private final RestClient http;
    private final ObjectMapper json;
    private final String apiKey;
    private final String remitente;
    private final String nombreRemitente;
    private final boolean habilitado;

    public CorreoBrevo(RestClient.Builder builder, String url, String apiKey, String remitente,
                       String nombreRemitente, boolean habilitado) {
        this(builder, new ObjectMapper(), url, apiKey, remitente, nombreRemitente, habilitado);
    }

    @Autowired
    public CorreoBrevo(RestClient.Builder builder, ObjectMapper json,
                       @Value("${app.correo.brevo-url:https://api.brevo.com}") String url,
                       @Value("${app.correo.brevo-api-key:}") String apiKey,
                       @Value("${app.correo.remitente:}") String remitente,
                       @Value("${app.correo.nombre-remitente:PlanillaPro}") String nombreRemitente,
                       @Value("${app.correo.habilitado:true}") boolean habilitado) {
        this.http = builder.baseUrl(url).build();
        this.json = json;
        this.apiKey = apiKey;
        this.remitente = remitente;
        this.nombreRemitente = nombreRemitente;
        this.habilitado = habilitado;
    }

    @Override
    public boolean activo() {
        return habilitado && !apiKey.isBlank() && !remitente.isBlank();
    }

    @Override
    public void enviar(String para, String nombre, String asunto, String texto) {
        if (!activo()) {
            throw new IllegalStateException("El envío de correos no está configurado");
        }
        Map<String, Object> cuerpo = Map.of(
                "sender", Map.of("name", nombreRemitente, "email", remitente),
                "to", List.of(Map.of("email", para, "name", nombre)),
                "subject", asunto,
                "textContent", texto);
        try {
            http.post().uri("/v3/smtp/email")
                    .header("api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    // Texto ya serializado: así la petición lleva Content-Length y no va por partes.
                    .body(aJson(cuerpo))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            // El mensaje de la excepción no incluye la clave (va en una cabecera).
            throw new CorreoException("Brevo no aceptó el correo: " + e.getMessage(), e);
        }
    }

    private String aJson(Map<String, Object> cuerpo) {
        try {
            return json.writeValueAsString(cuerpo);
        } catch (JsonProcessingException e) {
            throw new CorreoException("No se pudo armar el correo", e);
        }
    }
}
