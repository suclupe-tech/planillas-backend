package com.planillapro.backend.planilla.calculo;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class CalculadoraLiquidacionTest {

    private final CalculadoraLiquidacion calculadora = new CalculadoraLiquidacion(
            new CalculadoraCts(), new CalculadoraGratificacion(), new CalculadoraPlanilla());

    // RMV 1230 → asignación 123. ONP 13 %, EsSalud 9 %, AFP 10 % / 1.37 % / 1.6 %.
    private final ParametrosCalculo parametros = new ParametrosCalculo(
            new BigDecimal("1230"), new BigDecimal("10"), new BigDecimal("13"), new BigDecimal("9"),
            new BigDecimal("10"), new BigDecimal("1.37"), new BigDecimal("12234.34"), new BigDecimal("1.6"));

    private static final BigDecimal BONIFICACION = new BigDecimal("9");

    private Map<String, BigDecimal> calcular(String regimen, String sueldo, boolean hijos, LocalDate ingreso,
                                             LocalDate cese, String diasPendientes, String grati) {
        List<LineaCalculo> lineas = calculadora.calcular(
                new CalculadoraLiquidacion.Datos(regimen, "ONP", new BigDecimal(sueldo), hijos, ingreso, cese,
                        new BigDecimal(diasPendientes), new BigDecimal(grati), java.util.Map.of(), java.util.Map.of(), null),
                parametros, BONIFICACION);
        return lineas.stream().collect(Collectors.toMap(LineaCalculo::conceptoCodigo, LineaCalculo::monto));
    }

    @Test
    void general_ceseEl15DeMarzo_conVacacionesPendientes() {
        // RB = 2500 + 123 = 2623
        Map<String, BigDecimal> r = calcular("GENERAL", "2500", true,
                LocalDate.of(2026, 3, 1), LocalDate.of(2027, 3, 15), "30", "2623");

        // CTS: nov–15 mar = 4 meses 15 días; RC 2623 + 437.17 = 3060.17
        assertThat(r.get("CTS_TRUNCA")).isEqualByComparingTo("1147.56");
        // Gratificación: ene y feb completos = 2 meses → 874.33 + 9 %
        assertThat(r.get("GRATIFICACION_TRUNCA")).isEqualByComparingTo("874.33");
        assertThat(r.get("BONIFICACION_EXTRAORDINARIA")).isEqualByComparingTo("78.69");
        // Vacaciones truncas: desde el aniversario (1 mar) = 15 días → 2623 ÷ 360 × 15
        assertThat(r.get("VACACIONES_TRUNCAS")).isEqualByComparingTo("109.29");
        // 30 días pendientes = una remuneración
        assertThat(r.get("VACACIONES_NO_GOZADAS")).isEqualByComparingTo("2623.00");
        // Solo las vacaciones pagan ONP y EsSalud: 2732.29
        assertThat(r.get("ONP")).isEqualByComparingTo("355.20");
        assertThat(r.get("ESSALUD")).isEqualByComparingTo("245.91");
    }

    @Test
    void pequenaEmpresa_vacacionesAMitad_sinAsignacion() {
        // Ingreso 1 ene 2026, cese 30 jun 2026: 6 meses de récord → 2400 ÷ 12 × 6 × ½ = 600
        Map<String, BigDecimal> r = calcular("PEQUENA_EMPRESA", "2400", true,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30), "0", "0");

        assertThat(r.get("VACACIONES_TRUNCAS")).isEqualByComparingTo("600.00");
        // Gratificación: 6 meses × ½ remuneración = 1200
        assertThat(r.get("GRATIFICACION_TRUNCA")).isEqualByComparingTo("1200.00");
    }

    @Test
    void microEmpresa_soloVacaciones_sinEssalud() {
        Map<String, BigDecimal> r = calcular("MICRO_EMPRESA", "1800", false,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30), "0", "0");

        assertThat(r).doesNotContainKeys("CTS_TRUNCA", "GRATIFICACION_TRUNCA", "ESSALUD");
        // 1800 ÷ 12 × 6 × ½ = 450 → ONP 13 % = 58.50
        assertThat(r.get("VACACIONES_TRUNCAS")).isEqualByComparingTo("450.00");
        assertThat(r.get("ONP")).isEqualByComparingTo("58.50");
    }

    @Test
    void ceseA10DiasDelSemestreCts_pagaEsosDias() {
        // Antiguo, cese 10 may: CTS de 10 días → 2400 ÷ 360 × 10 = 66.67
        Map<String, BigDecimal> r = calcular("GENERAL", "2400", false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2027, 5, 10), "0", "0");

        assertThat(r.get("CTS_TRUNCA")).isEqualByComparingTo("66.67");
    }

    @Test
    void menosDeUnMesDeServicio_noCorrespondeNada() {
        Map<String, BigDecimal> r = calcular("GENERAL", "2400", false,
                LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 20), "0", "0");

        assertThat(r).isEmpty();
    }

    @Test
    void inicioDelSemestreCts() {
        assertThat(CalculadoraLiquidacion.inicioSemestreCts(LocalDate.of(2027, 3, 15))).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(CalculadoraLiquidacion.inicioSemestreCts(LocalDate.of(2026, 12, 2))).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(CalculadoraLiquidacion.inicioSemestreCts(LocalDate.of(2026, 7, 9))).isEqualTo(LocalDate.of(2026, 5, 1));
    }
}
