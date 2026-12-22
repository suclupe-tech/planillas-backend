package com.planillapro.backend.vacacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** DL 713, art. 18: acumular el descanso de un año con el del siguiente, gozando al menos 7 días seguidos. */
class AcumulacionVacacionesTest {

    // Año 1 de servicio: se gana el 01/01/2025 y su plazo normal vence el 31/12/2025.
    private static final LocalDate INGRESO = LocalDate.of(2024, 1, 1);

    private static Vacacion vacacion(String inicio, String fin) {
        Vacacion v = new Vacacion();
        v.setFechaInicio(LocalDate.parse(inicio));
        v.setFechaFin(LocalDate.parse(fin));
        return v;
    }

    @Test
    void sinAcuerdoElAnioVenceConIndemnizacion() {
        List<SaldoVacaciones.Vencimiento> v = SaldoVacaciones.vencimientos("GENERAL", INGRESO,
                LocalDate.of(2026, 1, 15), List.of(vacacion("2025-03-02", "2025-03-11")));

        assertThat(v).containsExactly(new SaldoVacaciones.Vencimiento(1, LocalDate.of(2025, 12, 31), 20));
    }

    @Test
    void conAcuerdoYDiezDiasGozadosNoVenceEnSuPlazoNormal() {
        List<Vacacion> gozadas = List.of(vacacion("2025-03-02", "2025-03-11"));

        assertThat(SaldoVacaciones.vencimientos("GENERAL", INGRESO, LocalDate.of(2026, 1, 15), gozadas, Set.of(1)))
                .isEmpty();
        assertThat(SaldoVacaciones.calcular("GENERAL", INGRESO, LocalDate.of(2026, 1, 15), gozadas, Set.of(1)).vencidos())
                .isZero();
    }

    @Test
    void losDiasAcumuladosSeGozanPrimeroEnElAnioSiguiente() {
        // 10 días del año 1 en 2025; en 2026 goza 20 (completa el año 1) y 30 (año 2).
        List<Vacacion> gozadas = List.of(
                vacacion("2025-03-02", "2025-03-11"),
                vacacion("2026-03-01", "2026-03-20"),
                vacacion("2026-07-01", "2026-07-30"));

        assertThat(SaldoVacaciones.vencimientos("GENERAL", INGRESO, LocalDate.of(2027, 1, 15), gozadas, Set.of(1)))
                .isEmpty();
    }

    @Test
    void siNoGozaLoAcumuladoVenceAlFinalDelPlazoExtendido() {
        List<SaldoVacaciones.Vencimiento> v = SaldoVacaciones.vencimientos("GENERAL", INGRESO,
                LocalDate.of(2027, 1, 15), List.of(vacacion("2025-03-02", "2025-03-11")), Set.of(1));

        assertThat(v).containsExactly(
                new SaldoVacaciones.Vencimiento(1, LocalDate.of(2026, 12, 31), 20),
                new SaldoVacaciones.Vencimiento(2, LocalDate.of(2026, 12, 31), 30));
    }

    @Test
    void sinUnDescansoDeSieteDiasSeguidosElAcuerdoNoSurteEfecto() {
        List<Vacacion> gozadas = List.of(vacacion("2025-03-02", "2025-03-06"), vacacion("2025-05-04", "2025-05-08"));

        assertThat(SaldoVacaciones.acumulacionesVigentes("GENERAL", INGRESO, gozadas, Set.of(1))).isEmpty();
        assertThat(SaldoVacaciones.vencimientos("GENERAL", INGRESO, LocalDate.of(2026, 1, 15), gozadas, Set.of(1)))
                .containsExactly(new SaldoVacaciones.Vencimiento(1, LocalDate.of(2025, 12, 31), 20));
    }

    @Test
    void elDescansoDeSieteDiasDebeSerDentroDelPlazoNormal() {
        // Los 7 días seguidos caen recién en 2026: ya fuera del plazo normal del año 1.
        List<Vacacion> gozadas = List.of(vacacion("2026-02-02", "2026-02-08"));

        assertThat(SaldoVacaciones.acumulacionesVigentes("GENERAL", INGRESO, gozadas, Set.of(1))).isEmpty();
    }

    @Test
    void unDescansoProgramadoAFuturoCuentaParaElAcuerdo() {
        List<Vacacion> programadas = List.of(vacacion("2025-11-03", "2025-11-09"));

        assertThat(SaldoVacaciones.acumulacionesVigentes("GENERAL", INGRESO, programadas, Set.of(1)))
                .containsExactly(1);
    }

    @Test
    void elSaldoMuestraElPlazoExtendido() {
        List<Vacacion> gozadas = List.of(vacacion("2025-03-02", "2025-03-11"));

        assertThat(SaldoVacaciones.calcular("GENERAL", INGRESO, LocalDate.of(2025, 6, 1), gozadas, Set.of(1))
                .proximoVencimiento()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(SaldoVacaciones.calcular("GENERAL", INGRESO, LocalDate.of(2025, 6, 1), gozadas)
                .proximoVencimiento()).isEqualTo(LocalDate.of(2025, 12, 31));
    }
}
