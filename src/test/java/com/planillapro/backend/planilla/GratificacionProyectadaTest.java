package com.planillapro.backend.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/** Meses de gratificación que se proyectan para la renta de quinta según la fecha de ingreso. */
class GratificacionProyectadaTest {

    @Test
    void semestreCompletoSiIngresoAntes() {
        assertThat(DetallePlanillaService.mesesEnSemestre(LocalDate.of(2024, 3, 1), 2027, 6)).isEqualTo(6);
        assertThat(DetallePlanillaService.mesesEnSemestre(LocalDate.of(2027, 7, 1), 2027, 12)).isEqualTo(6);
    }

    @Test
    void soloMesesCompletosSiIngresaDentroDelSemestre() {
        assertThat(DetallePlanillaService.mesesEnSemestre(LocalDate.of(2027, 10, 15), 2027, 12)).isEqualTo(2);
        assertThat(DetallePlanillaService.mesesEnSemestre(LocalDate.of(2027, 10, 1), 2027, 12)).isEqualTo(3);
    }

    @Test
    void ceroSiIngresaDespuesDelSemestre() {
        assertThat(DetallePlanillaService.mesesEnSemestre(LocalDate.of(2027, 8, 1), 2027, 6)).isZero();
    }
}
