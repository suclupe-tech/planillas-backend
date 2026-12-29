package com.planillapro.backend.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.suscripcion.Suscripcion.Estado;
import com.planillapro.backend.suscripcion.dto.EstadoSuscripcionDTO;

class SuscripcionTest {

    // 15/01/2027 al mediodía en Lima. 7 días de aviso, 5 de gracia, 30 de prueba.
    private final Suscripcion suscripcion = en("2027-01-15T17:00:00Z");

    private static Suscripcion en(String instante) {
        return new Suscripcion(Clock.fixed(Instant.parse(instante), ZoneOffset.UTC), 7, 5, 30);
    }

    private static LocalDate d(String fecha) {
        return LocalDate.parse(fecha);
    }

    @Test
    void sinFechaNoHayControlNiAviso() {
        assertThat(suscripcion.estado(null)).isEqualTo(Estado.SIN_CONTROL);
        assertThat(suscripcion.resumen(null).mensaje()).isNull();
        assertThat(suscripcion.soloLectura(null)).isFalse();
    }

    @Test
    void losLimitesDeCadaEstado() {
        assertThat(suscripcion.estado(d("2027-01-22"))).as("faltan 7 días").isEqualTo(Estado.AL_DIA);
        assertThat(suscripcion.estado(d("2027-01-21"))).as("faltan 6 días").isEqualTo(Estado.POR_VENCER);
        assertThat(suscripcion.estado(d("2027-01-15"))).as("vence hoy").isEqualTo(Estado.POR_VENCER);
        assertThat(suscripcion.estado(d("2027-01-14"))).as("venció ayer").isEqualTo(Estado.EN_GRACIA);
        assertThat(suscripcion.estado(d("2027-01-10"))).as("último día de gracia").isEqualTo(Estado.EN_GRACIA);
        assertThat(suscripcion.estado(d("2027-01-09"))).as("gracia agotada").isEqualTo(Estado.SOLO_LECTURA);
    }

    @Test
    void elDiaSeCuentaEnHoraDeLimaNoEnUtc() {
        // 16/01 03:00 UTC todavía es 15/01 en Lima: una suscripción pagada hasta el 15 sigue vigente.
        assertThat(en("2027-01-16T03:00:00Z").estado(d("2027-01-15"))).isEqualTo(Estado.POR_VENCER);
        assertThat(en("2027-01-16T06:00:00Z").estado(d("2027-01-15"))).isEqualTo(Estado.EN_GRACIA);
    }

    @Test
    void losAvisosDicenCuandoVenceYDesdeCuandoQuedaEnSoloLectura() {
        assertThat(suscripcion.resumen(d("2027-01-22")).mensaje()).isNull();

        EstadoSuscripcionDTO porVencer = suscripcion.resumen(d("2027-01-18"));
        assertThat(porVencer.diasRestantes()).isEqualTo(3);
        assertThat(porVencer.mensaje()).contains("vence el 18/01/2027 (en 3 días)");
        assertThat(suscripcion.resumen(d("2027-01-16")).mensaje()).contains("(en 1 día)");
        assertThat(suscripcion.resumen(d("2027-01-15")).mensaje()).contains("vence hoy");

        EstadoSuscripcionDTO gracia = suscripcion.resumen(d("2027-01-12"));
        assertThat(gracia.soloLecturaDesde()).isEqualTo(d("2027-01-18"));
        assertThat(gracia.mensaje()).contains("venció el 12/01/2027").contains("Desde el 18/01/2027");
        assertThat(en("2027-01-18T17:00:00Z").estado(d("2027-01-12"))).as("el día anunciado").isEqualTo(Estado.SOLO_LECTURA);

        EstadoSuscripcionDTO vencida = suscripcion.resumen(d("2027-01-01"));
        assertThat(vencida.diasRestantes()).isEqualTo(-14);
        assertThat(vencida.mensaje()).contains("solo lectura").contains("descargar");
    }

    @Test
    void unaEmpresaNuevaEmpiezaConElPeriodoDePrueba() {
        assertThat(suscripcion.finDePrueba()).isEqualTo(d("2027-02-14"));
    }
}
