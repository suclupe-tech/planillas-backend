package com.planillapro.backend.planilla.calculo;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.planilla.calculo.CalculadoraHorasExtra.Parametros;
import com.planillapro.backend.planilla.calculo.CalculadoraHorasExtra.Resultado;

class CalculadoraHorasExtraTest {

    private final CalculadoraHorasExtra calculadora = new CalculadoraHorasExtra();

    private final Parametros parametros = new Parametros(
            new BigDecimal("25"), new BigDecimal("35"), new BigDecimal("2"), new BigDecimal("8"));

    private static List<BigDecimal> horas(String... valores) {
        return java.util.Arrays.stream(valores).map(BigDecimal::new).toList();
    }

    @Test
    void sueldo2400_unaHora_pagaValorHoraMas25() {
        // 2400 / 30 / 8 = 10 por hora → 1 h × 1.25 = 12.50
        Resultado r = calculadora.calcular(new BigDecimal("2400"), horas("1"), parametros);

        assertThat(r.valorHora()).isEqualByComparingTo("10");
        assertThat(r.monto()).isEqualByComparingTo("12.50");
    }

    @Test
    void tresHorasEnUnDia_dosAl25YunaAl35() {
        // 2 × 12.50 + 1 × 13.50 = 38.50
        Resultado r = calculadora.calcular(new BigDecimal("2400"), horas("3"), parametros);

        assertThat(r.horasTramo1()).isEqualByComparingTo("2");
        assertThat(r.horasTramo2()).isEqualByComparingTo("1");
        assertThat(r.monto()).isEqualByComparingTo("38.50");
    }

    @Test
    void losTramosSeCuentanPorDia_noPorMes() {
        // Dos días de 2 h: las 4 h van al 25 % → 4 × 12.50 = 50.00
        Resultado r = calculadora.calcular(new BigDecimal("2400"), horas("2", "2"), parametros);

        assertThat(r.horasTramo2()).isEqualByComparingTo("0");
        assertThat(r.monto()).isEqualByComparingTo("50.00");
    }

    @Test
    void casoReal_sueldoConAsignacion_2623() {
        // 2623 / 240 = 10.929167; (2 × 1.25 + 1.5 × 1.25) × 10.929167 = 47.82
        Resultado r = calculadora.calcular(new BigDecimal("2623"), horas("2", "1.5"), parametros);

        assertThat(r.totalHoras()).isEqualByComparingTo("3.5");
        assertThat(r.monto()).isEqualByComparingTo("47.82");
    }

    @Test
    void sinHorasExtra_montoCero() {
        Resultado r = calculadora.calcular(new BigDecimal("2400"), horas("0"), parametros);

        assertThat(r.monto()).isEqualByComparingTo("0");
    }

    @Test
    void trabajoEnDescanso_pagaDobleValorHora() {
        // 2400 / 30 / 8 = 10 por hora → 5 h × 10 × 2 (sobretasa 100 %) = 100.00
        BigDecimal monto = calculadora.calcularDescanso(
                new BigDecimal("2400"), new BigDecimal("5"), new BigDecimal("100"), parametros);

        assertThat(monto).isEqualByComparingTo("100.00");
    }

    @Test
    void trabajoEnDescanso_noSeRepartePorTramos() {
        // 8 h en descanso: no hay 2 h al 25 % + 6 h al 35 %; las 8 h van al 100 % → 160.00
        BigDecimal monto = calculadora.calcularDescanso(
                new BigDecimal("2400"), new BigDecimal("8"), new BigDecimal("100"), parametros);

        assertThat(monto).isEqualByComparingTo("160.00");
    }

    @Test
    void sinHorasEnDescanso_noPagaNada() {
        assertThat(calculadora.calcularDescanso(new BigDecimal("2400"), BigDecimal.ZERO,
                new BigDecimal("100"), parametros)).isEqualByComparingTo("0");
    }
}
