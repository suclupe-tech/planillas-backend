package com.planillapro.backend.correo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class CorreoBrevoTest {

    private static final String URL = "https://api.brevo.test";

    @Test
    void enviaPorLaApiConLaClaveEnLaCabecera() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        CorreoBrevo correo = new CorreoBrevo(builder, URL, "clave-de-prueba", "avisos@planillapro.test", "PlanillaPro", true);

        servidor.expect(requestTo(URL + "/v3/smtp/email"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "clave-de-prueba"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.sender.email").value("avisos@planillapro.test"))
                .andExpect(jsonPath("$.to[0].email").value("ana@cliente.test"))
                .andExpect(jsonPath("$.subject").value("Asunto"))
                .andExpect(jsonPath("$.textContent").value("Texto"))
                .andRespond(withSuccess("{\"messageId\":\"x\"}", MediaType.APPLICATION_JSON));

        correo.enviar("ana@cliente.test", "Ana Quispe", "Asunto", "Texto");
        servidor.verify();
    }

    @Test
    void unRechazoDelProveedorEsUnaCorreoExceptionSinLaClave() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        CorreoBrevo correo = new CorreoBrevo(builder, URL, "clave-secreta-123", "avisos@planillapro.test", "PlanillaPro", true);
        servidor.expect(requestTo(URL + "/v3/smtp/email")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> correo.enviar("ana@cliente.test", "Ana", "Asunto", "Texto"))
                .isInstanceOf(CorreoException.class)
                .hasMessageNotContaining("clave-secreta-123");
    }

    @Test
    void sinClaveSinRemitenteODeshabilitadoNoEstaActivo() {
        assertThat(new CorreoBrevo(RestClient.builder(), URL, "", "a@b.test", "P", true).activo()).isFalse();
        assertThat(new CorreoBrevo(RestClient.builder(), URL, "k", "", "P", true).activo()).isFalse();
        assertThat(new CorreoBrevo(RestClient.builder(), URL, "k", "a@b.test", "P", false).activo()).isFalse();
        assertThat(new CorreoBrevo(RestClient.builder(), URL, "k", "a@b.test", "P", true).activo()).isTrue();
    }
}
