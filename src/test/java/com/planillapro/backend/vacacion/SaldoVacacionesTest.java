package com.planillapro.backend.vacacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class SaldoVacacionesTest {

    private static Vacacion vacacion(String inicio, String fin) {
        Vacacion v = new Vacacion();
        v.setFechaInicio(LocalDate.parse(inicio));
        v.setFechaFin(LocalDate.parse(fin));
        return v;
    }

    @Test
    void dosAniosConQuinceDiasGozados_quinceVencidos() {
        // Ingreso 1/3/2024. Al 8/12/2026: 2 años → 60 ganados, 15 gozados → 45 pendientes.
        // Los 30 del primer año debían gozarse antes del 1/3/2026: faltaron 15 → vencidos.
        SaldoVacaciones.Resultado r = SaldoVacaciones.calcular("GENERAL", LocalDate.of(2024, 3, 1),
                LocalDate.of(2026, 12, 8), List.of(vacacion("2025-04-01", "2025-04-15")));

        assertThat(r.ganados()).isEqualTo(60);
        assertThat(r.gozados()).isEqualTo(15);
        assertThat(r.pendientes()).isEqualTo(45);
        assertThat(r.vencidos()).isEqualTo(15);
        assertThat(r.proximoVencimiento()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(r.truncos()).isEqualTo(22); // 9 meses del año en curso
    }

    @Test
    void pequenaEmpresa_ganaQuinceDiasPorAnio() {
        SaldoVacaciones.Resultado r = SaldoVacaciones.calcular("PEQUENA_EMPRESA", LocalDate.of(2025, 1, 1),
                LocalDate.of(2026, 6, 1), List.of());

        assertThat(r.diasPorAnio()).isEqualTo(15);
        assertThat(r.pendientes()).isEqualTo(15);
        assertThat(r.vencidos()).isZero();
        assertThat(r.proximoVencimiento()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void vacacionesAdelantadas_saldoNegativo() {
        SaldoVacaciones.Resultado r = SaldoVacaciones.calcular("GENERAL", LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 12, 8), List.of(vacacion("2026-08-01", "2026-08-10")));

        assertThat(r.pendientes()).isEqualTo(-10);
        assertThat(r.vencidos()).isZero();
    }

    @Test
    void vacacionesEnCurso_cuentanHastaLaFecha() {
        SaldoVacaciones.Resultado r = SaldoVacaciones.calcular("GENERAL", LocalDate.of(2024, 1, 1),
                LocalDate.of(2025, 6, 5), List.of(vacacion("2025-06-01", "2025-06-30")));

        assertThat(r.gozados()).isEqualTo(5);
        assertThat(r.pendientes()).isEqualTo(25);
    }
}
