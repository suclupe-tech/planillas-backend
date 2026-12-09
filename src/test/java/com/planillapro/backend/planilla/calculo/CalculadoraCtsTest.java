package com.planillapro.backend.planilla.calculo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.planilla.calculo.CalculadoraCts.Datos;
import com.planillapro.backend.planilla.calculo.CalculadoraCts.Parametros;
import com.planillapro.backend.planilla.calculo.CalculadoraCts.Resultado;
import com.planillapro.backend.shared.exception.BusinessException;

class CalculadoraCtsTest {

    private final CalculadoraCts calculadora = new CalculadoraCts();

    // RMV 1230 → asignación familiar 123
    private final Parametros parametros = new Parametros(new BigDecimal("1230"), new BigDecimal("10"));

    // Semestre del depósito de noviembre 2026
    private static final LocalDate INICIO = LocalDate.of(2026, 5, 1);
    private static final LocalDate FIN = LocalDate.of(2026, 10, 31);
    private static final LocalDate ANTIGUO = LocalDate.of(2020, 1, 1);

    private Datos datos(String regimen, String sueldo, boolean hijos, LocalDate ingreso, String grati,
                        List<BigDecimal> horasExtra) {
        return new Datos(regimen, new BigDecimal(sueldo), hijos, ingreso, INICIO, FIN,
                new BigDecimal(grati), java.util.Map.of("Horas extra", horasExtra));
    }

    private static List<BigDecimal> montos(String... valores) {
        return java.util.Arrays.stream(valores).map(BigDecimal::new).toList();
    }

    @Test
    void general_semestreCompleto_esMediaRemuneracionComputable() {
        // RC = 2500 + 123 + 2623/6 (437.17) = 3060.17 → ÷ 12 × 6 = 1530.09 (1530.085)
        Resultado r = calculadora.calcular(datos("GENERAL", "2500", true, ANTIGUO, "2623", List.of()), parametros);

        assertThat(r.sextoGratificacion()).isEqualByComparingTo("437.17");
        assertThat(r.remuneracionComputable()).isEqualByComparingTo("3060.17");
        assertThat(r.meses()).isEqualTo(6);
        assertThat(r.monto()).isEqualByComparingTo("1530.09");
    }

    @Test
    void ingresoAMitadDeMes_cuentaMesesYDias() {
        // Del 16/08 al 31/10: 2 meses y 16 días. RC 2400 → 400 + 106.67 = 506.67
        Resultado r = calculadora.calcular(
                datos("GENERAL", "2400", false, LocalDate.of(2026, 8, 16), "0", List.of()), parametros);

        assertThat(r.meses()).isEqualTo(2);
        assertThat(r.dias()).isEqualTo(16);
        assertThat(r.monto()).isEqualByComparingTo("506.67");
    }

    @Test
    void menosDeUnMes_noCorresponde() {
        Resultado r = calculadora.calcular(
                datos("GENERAL", "2400", false, LocalDate.of(2026, 10, 10), "0", List.of()), parametros);

        assertThat(r).isNull();
    }

    @Test
    void pequenaEmpresa_pagaLaMitad_sinAsignacionFamiliar() {
        // RC = 2400 → 1200 × 0.5 = 600
        Resultado r = calculadora.calcular(datos("PEQUENA_EMPRESA", "2400", true, ANTIGUO, "0", List.of()), parametros);

        assertThat(r.asignacionFamiliar()).isEqualByComparingTo("0");
        assertThat(r.monto()).isEqualByComparingTo("600.00");
    }

    @Test
    void microEmpresa_noCorresponde() {
        assertThatThrownBy(() -> calculadora.calcular(
                datos("MICRO_EMPRESA", "2400", false, ANTIGUO, "0", List.of()), parametros))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void horasExtraEnTresMeses_entranAlPromedio() {
        // (60 + 60 + 60) ÷ 6 = 30 → RC 2430 → 1215
        Resultado r = calculadora.calcular(
                datos("GENERAL", "2400", false, ANTIGUO, "0", montos("60", "0", "60", "60")), parametros);

        assertThat(r.promedioVariables()).isEqualByComparingTo("30.00");
        assertThat(r.monto()).isEqualByComparingTo("1215.00");
    }

    @Test
    void horasExtraEnSoloDosMeses_noEntran() {
        Resultado r = calculadora.calcular(
                datos("GENERAL", "2400", false, ANTIGUO, "0", montos("100", "100")), parametros);

        assertThat(r.promedioVariables()).isEqualByComparingTo("0");
    }

    @Test
    void semestresValidos() {
        calculadora.validarSemestre(LocalDate.of(2026, 11, 1), LocalDate.of(2027, 4, 30));
        calculadora.validarSemestre(LocalDate.of(2026, 5, 1), LocalDate.of(2026, 10, 31));

        assertThatThrownBy(() -> calculadora.validarSemestre(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30)))
                .isInstanceOf(BusinessException.class);
    }
}
