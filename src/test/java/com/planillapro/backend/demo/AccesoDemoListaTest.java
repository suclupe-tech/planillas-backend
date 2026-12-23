package com.planillapro.backend.demo;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Las credenciales solo se entregan cuando los datos demo ya están guardados. */
class AccesoDemoListaTest {

    @Test
    void mientrasCargaResponde503YLuegoEntregaLasCredenciales() {
        EstadoDemo estado = new EstadoDemo();
        AccesoDemoController controller = new AccesoDemoController(estado, "demo@planillapro.pe",
                "plataforma@planillapro.pe", "ClaveDePrueba1");

        assertThat(controller.acceso().getStatusCode().value()).isEqualTo(503);
        assertThat(controller.acceso().getHeaders().getFirst("Retry-After")).isEqualTo("3");

        estado.marcarLista();

        assertThat(controller.acceso().getStatusCode().value()).isEqualTo(200);
        assertThat(controller.acceso().getBody().email()).isEqualTo("demo@planillapro.pe");
        assertThat(controller.acceso().getBody().emailPlataforma()).isEqualTo("plataforma@planillapro.pe");
    }
}
