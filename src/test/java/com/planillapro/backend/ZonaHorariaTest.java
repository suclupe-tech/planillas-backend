package com.planillapro.backend;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

class ZonaHorariaTest {

    @Test
    void laAplicacionTrabajaEnHoraDePeru() {
        TimeZone antes = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));   // como el servidor de Render

            ZonaHoraria.fijar();

            assertThat(ZoneId.systemDefault()).isEqualTo(ZoneId.of("America/Lima"));
            // 23:35 en Lima del 25/12 no debe verse como 04:35 del 26/12.
            LocalDateTime ahoraUtc = LocalDateTime.now(ZoneOffset.UTC);
            long minutos = java.time.Duration.between(LocalDateTime.now(), ahoraUtc).toMinutes();
            assertThat(Math.round(minutos / 60.0)).isEqualTo(5);
        } finally {
            TimeZone.setDefault(antes);
        }
    }

    @Test
    void lasPruebasCorrenEnHoraDePeruComoLaAplicacion() {
        assertThat(ZoneId.systemDefault()).isEqualTo(ZoneId.of("America/Lima"));
    }
}
