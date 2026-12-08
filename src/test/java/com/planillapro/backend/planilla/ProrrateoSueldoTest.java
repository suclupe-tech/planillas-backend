package com.planillapro.backend.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.trabajador.Trabajador;

class ProrrateoSueldoTest {

    private static PeriodoPlanilla mes(int anio, int mes) {
        LocalDate inicio = LocalDate.of(anio, mes, 1);
        PeriodoPlanilla periodo = new PeriodoPlanilla();
        periodo.setTipo("MENSUAL");
        periodo.setFechaInicio(inicio);
        periodo.setFechaFin(inicio.withDayOfMonth(inicio.lengthOfMonth()));
        return periodo;
    }

    private static Trabajador trabajador(LocalDate ingreso, LocalDate cese) {
        Trabajador t = new Trabajador();
        t.setFechaIngreso(ingreso);
        t.setFechaCese(cese);
        return t;
    }

    private static int dias(PeriodoPlanilla p, Trabajador t) {
        return DetallePlanillaService.calcularDiasLaborados(p, t);
    }

    @Test
    void mesCompleto_son30Dias_inclusoEnFebreroYMesesDe31() {
        Trabajador antiguo = trabajador(LocalDate.of(2020, 1, 1), null);

        assertThat(dias(mes(2027, 1), antiguo)).isEqualTo(30);
        assertThat(dias(mes(2027, 2), antiguo)).isEqualTo(30);
    }

    @Test
    void ingresoElDia16_de30_pagaLaMitad() {
        // Junio: del 16 al 30 = 15 días → 2400 / 30 × 15 = 1200
        Trabajador nuevo = trabajador(LocalDate.of(2027, 6, 16), null);

        int d = dias(mes(2027, 6), nuevo);

        assertThat(d).isEqualTo(15);
        assertThat(DetallePlanillaService.sueldoProrrateado(new BigDecimal("2400"), d)).isEqualByComparingTo("1200.00");
    }

    @Test
    void ceseElDia10_pagaDiezDias() {
        Trabajador cesado = trabajador(LocalDate.of(2020, 1, 1), LocalDate.of(2027, 3, 10));

        int d = dias(mes(2027, 3), cesado);

        assertThat(d).isEqualTo(10);
        assertThat(DetallePlanillaService.sueldoProrrateado(new BigDecimal("2500"), d)).isEqualByComparingTo("833.33");
    }

    @Test
    void ingresoDespuesDelPeriodo_ceroDias() {
        Trabajador futuro = trabajador(LocalDate.of(2027, 3, 1), null);

        assertThat(dias(mes(2027, 1), futuro)).isZero();
    }

    @Test
    void mesDe31_ingresoElDia2_noPasaDe30() {
        Trabajador t = trabajador(LocalDate.of(2027, 1, 2), null);

        assertThat(DetallePlanillaService.sueldoProrrateado(new BigDecimal("2400"), dias(mes(2027, 1), t)))
                .isEqualByComparingTo("2400");
    }
}
