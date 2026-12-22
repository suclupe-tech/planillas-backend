package com.planillapro.backend.vacacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** D.S. 002-2019-TR, art. 8: 15 días seguidos (o 7 + 8) y el resto en tramos de 1 día o más. */
class FraccionamientoVacacionesTest {

    private static final LocalDate INGRESO = LocalDate.of(2024, 1, 1);

    private final List<Vacacion> registradas = new ArrayList<>();

    /** Registra el periodo si la regla lo permite; devuelve el error, o null si se aceptó. */
    private String registrar(String regimen, String inicio, String fin) {
        Vacacion v = new Vacacion();
        v.setFechaInicio(LocalDate.parse(inicio));
        v.setFechaFin(LocalDate.parse(fin));
        List<Vacacion> todas = new ArrayList<>(registradas);
        todas.add(v);
        String error = SaldoVacaciones.validarFraccionamiento(regimen, INGRESO, todas, v);
        if (error == null) {
            registradas.add(v);
        }
        return error;
    }

    private String registrar(String inicio, String fin) {
        return registrar("GENERAL", inicio, fin);
    }

    @Test
    void treintaDiasSeguidosSePermiten() {
        assertThat(registrar("2025-02-01", "2025-03-02")).isNull();
    }

    @Test
    void quinceSeguidosYElRestoDiaPorDia() {
        assertThat(registrar("2025-02-01", "2025-02-15")).isNull();
        for (int i = 0; i < 15; i++) {
            String dia = LocalDate.of(2025, 4, 1).plusDays(i * 2L).toString();
            assertThat(registrar(dia, dia)).isNull();
        }
    }

    @Test
    void elOrdenEsLibre_primeroLosDiasSueltos() {
        for (int i = 0; i < 15; i++) {
            String dia = LocalDate.of(2025, 2, 2).plusDays(i * 2L).toString();
            assertThat(registrar(dia, dia)).isNull();
        }
        assertThat(registrar("2025-06-01", "2025-06-15")).isNull();
    }

    @Test
    void tramosDeSieteYOchoCuentanComoBloquePrincipal() {
        assertThat(registrar("2025-02-01", "2025-02-07")).isNull();
        assertThat(registrar("2025-05-01", "2025-05-08")).isNull();
        assertThat(registrar("2025-07-01", "2025-07-05")).isNull();
        assertThat(registrar("2025-08-01", "2025-08-10")).isNull();
    }

    @Test
    void tramosCortosQueDejanMenosDeQuinceDiasSeRechazan() {
        assertThat(registrar("2025-02-02", "2025-02-06")).isNull();
        assertThat(registrar("2025-03-02", "2025-03-06")).isNull();
        assertThat(registrar("2025-04-02", "2025-04-06")).isNull();

        String error = registrar("2025-05-04", "2025-05-08");

        assertThat(error).contains("año 1").contains("15 días seguidos").contains("quedarían 10 días");
        assertThat(registradas).hasSize(3);
    }

    @Test
    void conUnTramoDeOchoBastanSieteMas() {
        assertThat(registrar("2025-02-01", "2025-02-08")).isNull();
        assertThat(registrar("2025-03-01", "2025-03-06")).isNull(); // 6 días: quedan 16
        assertThat(registrar("2025-05-01", "2025-05-07")).isNull();
    }

    @Test
    void conUnTramoDeOchoNoSeDejanMenosDeSiete() {
        assertThat(registrar("2025-02-01", "2025-02-08")).isNull();
        assertThat(registrar("2025-03-02", "2025-03-07")).isNull(); // 6 días
        assertThat(registrar("2025-04-02", "2025-04-07")).isNull(); // 6 días: quedan 10
        assertThat(registrar("2025-05-02", "2025-05-05")).contains("quedarían 6 días");
    }

    @Test
    void periodosPegadosCuentanComoUnSoloTramo() {
        assertThat(registrar("2025-02-10", "2025-02-14")).isNull();
        assertThat(registrar("2025-02-15", "2025-02-24")).isNull(); // 10-24 = 15 seguidos
        for (int i = 0; i < 15; i++) {
            String dia = LocalDate.of(2025, 5, 1).plusDays(i * 2L).toString();
            assertThat(registrar(dia, dia)).isNull();
        }
    }

    @Test
    void elSegundoAnioSeValidaAparte() {
        assertThat(registrar("2025-02-01", "2025-03-02")).isNull(); // año 1 completo
        assertThat(registrar("2026-02-02", "2026-02-06")).isNull();
        assertThat(registrar("2026-03-02", "2026-03-06")).isNull();
        assertThat(registrar("2026-04-02", "2026-04-06")).isNull();
        assertThat(registrar("2026-05-04", "2026-05-08")).contains("año 2");
    }

    @Test
    void regimenEspecialNoSeValida() {
        for (int i = 0; i < 10; i++) {
            String dia = LocalDate.of(2025, 2, 2).plusDays(i * 2L).toString();
            assertThat(registrar("PEQUENA_EMPRESA", dia, dia)).isNull();
        }
    }
}
