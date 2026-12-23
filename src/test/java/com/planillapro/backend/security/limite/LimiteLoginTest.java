package com.planillapro.backend.security.limite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import jakarta.servlet.http.HttpServletRequest;

class LimiteLoginTest {

    /** Reloj que avanza a mano. */
    static class Reloj extends Clock {
        Instant ahora = Instant.parse("2026-12-23T10:00:00Z");
        void avanzar(Duration d) { ahora = ahora.plus(d); }
        @Override public Instant instant() { return ahora; }
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
    }

    private final Reloj reloj = new Reloj();
    private final LimiteLogin limite = new LimiteLogin(List.of("demo@planillapro.pe", ""), reloj);

    @Test
    void diezFallosBloqueanLaCuentaDesdeCualquierIp() {
        for (int i = 0; i < 9; i++) {
            limite.registrarFallo("10.0.0." + i, "ana@x.pe");
        }
        assertThat(limite.segundosDeEspera("10.0.0.99", "ana@x.pe")).isZero();

        limite.registrarFallo("10.0.0.50", "ana@x.pe");

        assertThat(limite.segundosDeEspera("10.0.0.99", "ana@x.pe")).isBetween(899L, 901L);
        assertThat(limite.segundosDeEspera("10.0.0.99", "otra@x.pe")).as("otras cuentas siguen libres").isZero();
    }

    @Test
    void elBloqueoSeLiberaCuandoElFalloMasAntiguoSaleDeLaVentana() {
        for (int i = 0; i < 10; i++) {
            limite.registrarFallo("10.0.0.1", "ana@x.pe");
            reloj.avanzar(Duration.ofMinutes(1));
        }
        // El primer fallo fue hace 10 min: faltan 5 para que salga de la ventana de 15.
        assertThat(limite.segundosDeEspera("10.0.0.2", "ana@x.pe")).isBetween(299L, 301L);
        reloj.avanzar(Duration.ofMinutes(5).plusSeconds(1));
        assertThat(limite.segundosDeEspera("10.0.0.2", "ana@x.pe")).isZero();
    }

    @Test
    void treintaFallosBloqueanLaIpParaCualquierCuenta() {
        for (int i = 0; i < 30; i++) {
            limite.registrarFallo("198.51.100.4", "victima" + i + "@x.pe");
        }
        assertThat(limite.segundosDeEspera("198.51.100.4", "nueva@x.pe")).isPositive();
        assertThat(limite.segundosDeEspera("198.51.100.5", "nueva@x.pe")).isZero();
    }

    @Test
    void laCuentaPublicaDeLaDemoNoSeBloqueaPorCuenta() {
        for (int i = 0; i < 25; i++) {
            limite.registrarFallo("10.1.0." + i, "demo@planillapro.pe");
        }
        assertThat(limite.segundosDeEspera("10.2.0.1", "demo@planillapro.pe"))
                .as("nadie puede dejar la demo inutilizable para los demás").isZero();
    }

    @Test
    void elExitoLimpiaLaCuentaPeroNoLaIp() {
        for (int i = 0; i < 29; i++) {
            limite.registrarFallo("10.3.0.1", "ana@x.pe");
        }
        limite.registrarExito("ana@x.pe");
        assertThat(limite.segundosDeEspera("10.3.0.2", "ana@x.pe")).isZero();

        limite.registrarFallo("10.3.0.1", "ana@x.pe");
        assertThat(limite.segundosDeEspera("10.3.0.1", "otra@x.pe")).as("la IP sigue contando").isPositive();
    }

    @Test
    void elContadorTieneTopeDeClaves() {
        ContadorFallos<String> contador = new ContadorFallos<>(3, Duration.ofMinutes(15), 100, reloj);
        for (int i = 0; i < 1000; i++) {
            contador.registrarFallo("email" + i);
        }
        assertThat(contador.claves()).isLessThanOrEqualTo(100);

        for (int i = 0; i < 3; i++) {
            contador.registrarFallo("atacado");
        }
        for (int i = 0; i < 500; i++) {
            contador.registrarFallo("relleno" + i);
        }
        assertThat(contador.bloqueado("atacado")).as("las claves bloqueadas no se descartan").isTrue();
    }

    @Test
    void ipDelClientePrefiereCloudflareYDescartaValoresRaros() {
        assertThat(IpCliente.de(peticion("203.0.113.9", "198.51.100.1, 10.0.0.1", "10.9.9.9"))).isEqualTo("203.0.113.9");
        assertThat(IpCliente.de(peticion(null, " 198.51.100.1 , 10.0.0.1", "10.9.9.9"))).isEqualTo("198.51.100.1");
        assertThat(IpCliente.de(peticion(null, "2001:db8::1", "10.9.9.9"))).isEqualTo("2001:db8::1");
        assertThat(IpCliente.de(peticion("<script>", "x".repeat(500), "10.9.9.9"))).isEqualTo("10.9.9.9");
        assertThat(IpCliente.de(peticion(null, null, "10.9.9.9"))).isEqualTo("10.9.9.9");
    }

    private static HttpServletRequest peticion(String cf, String xff, String remota) {
        HttpServletRequest r = mock(HttpServletRequest.class);
        when(r.getHeader("CF-Connecting-IP")).thenReturn(cf);
        when(r.getHeader("X-Forwarded-For")).thenReturn(xff);
        when(r.getRemoteAddr()).thenReturn(remota);
        return r;
    }
}
