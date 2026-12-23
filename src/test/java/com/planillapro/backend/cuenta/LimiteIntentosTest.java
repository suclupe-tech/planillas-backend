package com.planillapro.backend.cuenta;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class LimiteIntentosTest {

    private final AtomicReference<Instant> ahora = new AtomicReference<>(Instant.parse("2026-12-23T10:00:00Z"));
    private final LimiteIntentos limite = new LimiteIntentos(new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return ahora.get(); }
    });

    @Test
    void bloqueaAlQuintoFalloYSeLiberaPasadaLaVentana() {
        for (int i = 0; i < 4; i++) {
            limite.registrarFallo(1L);
        }
        assertThat(limite.bloqueado(1L)).isFalse();
        limite.registrarFallo(1L);
        assertThat(limite.bloqueado(1L)).isTrue();
        assertThat(limite.bloqueado(2L)).as("otro usuario no se ve afectado").isFalse();

        ahora.set(ahora.get().plus(Duration.ofMinutes(16)));
        assertThat(limite.bloqueado(1L)).isFalse();
    }

    @Test
    void unAciertoReiniciaElConteo() {
        for (int i = 0; i < 4; i++) {
            limite.registrarFallo(1L);
        }
        limite.limpiar(1L);
        limite.registrarFallo(1L);
        assertThat(limite.bloqueado(1L)).isFalse();
    }
}
