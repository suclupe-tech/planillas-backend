package com.planillapro.backend.vacacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.planilla.calculo.IndemnizacionVacacional;
import com.planillapro.backend.planilla.calculo.LineaCalculo;

class VencimientosVacacionesTest {

    private static final LocalDate INGRESO = LocalDate.of(2024, 3, 1);

    private static Vacacion vacacion(String inicio, String fin) {
        Vacacion v = new Vacacion();
        v.setFechaInicio(LocalDate.parse(inicio));
        v.setFechaFin(LocalDate.parse(fin));
        return v;
    }

    @Test
    void primerAnioConQuinceGozados_vencenQuinceEl1DeMarzo() {
        List<SaldoVacaciones.Vencimiento> v = SaldoVacaciones.vencimientos("GENERAL", INGRESO,
                LocalDate.of(2026, 12, 8), List.of(vacacion("2025-04-01", "2025-04-15")));

        assertThat(v).containsExactly(new SaldoVacaciones.Vencimiento(1, LocalDate.of(2026, 2, 28), 15));
        assertThat(v.get(0).fechaVencimiento()).isEqualTo(LocalDate.of(2026, 3, 1));
    }

    @Test
    void elUltimoDiaDelPlazoAunNoVence() {
        assertThat(SaldoVacaciones.vencimientos("GENERAL", INGRESO, LocalDate.of(2026, 2, 28), List.of())).isEmpty();
        assertThat(SaldoVacaciones.vencimientos("GENERAL", INGRESO, LocalDate.of(2026, 3, 1), List.of()))
                .extracting(SaldoVacaciones.Vencimiento::dias).containsExactly(30);
    }

    @Test
    void diasGozadosTarde_cuentanParaElAnioSiguiente() {
        // Año 1 vence completo (30 días). Los 30 días gozados en 2026 ya no lo salvan:
        // cuentan para el año 2, que vence el 1/3/2027 sin días pendientes.
        List<SaldoVacaciones.Vencimiento> v = SaldoVacaciones.vencimientos("GENERAL", INGRESO,
                LocalDate.of(2027, 6, 1), List.of(vacacion("2026-06-01", "2026-06-30")));

        assertThat(v).containsExactly(new SaldoVacaciones.Vencimiento(1, LocalDate.of(2026, 2, 28), 30));
    }

    @Test
    void pequenaEmpresa_quinceDiasPorAnio() {
        List<SaldoVacaciones.Vencimiento> v = SaldoVacaciones.vencimientos("PEQUENA_EMPRESA", INGRESO,
                LocalDate.of(2026, 3, 1), List.of(vacacion("2025-05-01", "2025-05-05")));

        assertThat(v).extracting(SaldoVacaciones.Vencimiento::dias).containsExactly(10);
    }

    @Test
    void indemnizacion_esRemuneracionEntre30PorDia() {
        LineaCalculo linea = IndemnizacionVacacional.linea(
                List.of(new SaldoVacaciones.Vencimiento(1, LocalDate.of(2026, 2, 28), 15)),
                new BigDecimal("2113.00"));

        assertThat(linea.monto()).isEqualByComparingTo("1056.50");
        assertThat(linea.observacion()).contains("15 días del año 1", "01/03/2026", "÷ 30 × 15");
        assertThat(IndemnizacionVacacional.linea(List.of(), BigDecimal.TEN)).isNull();
    }
}
