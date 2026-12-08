package com.planillapro.backend.planilla.calculo;

import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion.DatosGratificacion;
import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion.ParametrosGratificacion;
import com.planillapro.backend.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CalculadoraGratificacionTest {

    private final CalculadoraGratificacion calculadora = new CalculadoraGratificacion();

    // RMV 1230 → asignación familiar 123. Bonificación 9 %.
    private final ParametrosGratificacion parametros = new ParametrosGratificacion(
            new BigDecimal("1230"), new BigDecimal("10"), new BigDecimal("9"));

    private static final LocalDate INICIO_DIC = LocalDate.of(2026, 7, 1);
    private static final LocalDate FIN_DIC = LocalDate.of(2026, 12, 31);

    private DatosGratificacion datos(String regimen, String sueldo, boolean hijos, LocalDate ingreso) {
        return new DatosGratificacion(regimen, new BigDecimal(sueldo), hijos, ingreso, INICIO_DIC, FIN_DIC);
    }

    private BigDecimal monto(List<LineaCalculo> lineas, String codigo) {
        return lineas.stream()
                .filter(l -> l.conceptoCodigo().equals(codigo))
                .map(LineaCalculo::monto)
                .findFirst()
                .orElse(null);
    }

    @Test
    void general_semestreCompleto_conHijos_pagaSueldoMasAsignacionYBonificacion() {
        List<LineaCalculo> lineas = calculadora.calcular(
                datos("GENERAL", "2500", true, LocalDate.of(2020, 5, 10)), parametros);

        // (2500 + 123) × 6/6 = 2623.00 ; 9 % = 236.07
        assertThat(monto(lineas, "GRATIFICACION")).isEqualByComparingTo("2623.00");
        assertThat(monto(lineas, "BONIFICACION_EXTRAORDINARIA")).isEqualByComparingTo("236.07");
    }

    @Test
    void general_ingresoAMitadDeSemestre_pagaProporcional() {
        // Ingresó el 15/09: cuentan octubre, noviembre y diciembre → 3 meses.
        List<LineaCalculo> lineas = calculadora.calcular(
                datos("GENERAL", "3000", false, LocalDate.of(2026, 9, 15)), parametros);

        // 3000 × 3/6 = 1500.00 ; 9 % = 135.00
        assertThat(monto(lineas, "GRATIFICACION")).isEqualByComparingTo("1500.00");
        assertThat(monto(lineas, "BONIFICACION_EXTRAORDINARIA")).isEqualByComparingTo("135.00");
    }

    @Test
    void pequenaEmpresa_pagaMediaRemuneracionSinAsignacionFamiliar() {
        List<LineaCalculo> lineas = calculadora.calcular(
                datos("PEQUENA_EMPRESA", "2500", true, LocalDate.of(2020, 1, 1)), parametros);

        // 2500 × 0.5 × 6/6 = 1250.00 ; 9 % = 112.50
        assertThat(monto(lineas, "GRATIFICACION")).isEqualByComparingTo("1250.00");
        assertThat(monto(lineas, "BONIFICACION_EXTRAORDINARIA")).isEqualByComparingTo("112.50");
    }

    @Test
    void pequenaEmpresa_proporcional() {
        // Ingresó el 01/08: cuentan agosto a diciembre → 5 meses.
        List<LineaCalculo> lineas = calculadora.calcular(
                datos("PEQUENA_EMPRESA", "1800", false, LocalDate.of(2026, 8, 1)), parametros);

        // 1800 × 0.5 × 5/6 = 750.00 ; 9 % = 67.50
        assertThat(monto(lineas, "GRATIFICACION")).isEqualByComparingTo("750.00");
        assertThat(monto(lineas, "BONIFICACION_EXTRAORDINARIA")).isEqualByComparingTo("67.50");
    }

    @Test
    void microEmpresa_noCorrespondeGratificacion() {
        assertThatThrownBy(() -> calculadora.calcular(
                datos("MICRO_EMPRESA", "1500", false, LocalDate.of(2020, 1, 1)), parametros))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("microempresas");
    }

    @Test
    void sinMesCompleto_noGeneraLineas() {
        // Ingresó el 02/12: no completa ningún mes del semestre.
        List<LineaCalculo> lineas = calculadora.calcular(
                datos("GENERAL", "2500", false, LocalDate.of(2026, 12, 2)), parametros);

        assertThat(lineas).isEmpty();
    }

    @Test
    void mesesComputables_casosLimite() {
        assertThat(calculadora.mesesComputables(LocalDate.of(2026, 7, 1), INICIO_DIC, FIN_DIC)).isEqualTo(6);
        assertThat(calculadora.mesesComputables(LocalDate.of(2026, 7, 2), INICIO_DIC, FIN_DIC)).isEqualTo(5);
        assertThat(calculadora.mesesComputables(LocalDate.of(2026, 12, 1), INICIO_DIC, FIN_DIC)).isEqualTo(1);
        assertThat(calculadora.mesesComputables(LocalDate.of(2027, 1, 1), INICIO_DIC, FIN_DIC)).isZero();
        assertThat(calculadora.mesesComputables(LocalDate.of(2019, 3, 20), INICIO_DIC, FIN_DIC)).isEqualTo(6);
    }

    @Test
    void validarSemestre_aceptaSoloSemestresExactos() {
        calculadora.validarSemestre(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30));
        calculadora.validarSemestre(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 31));

        assertThatThrownBy(() -> calculadora.validarSemestre(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> calculadora.validarSemestre(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30)))
                .isInstanceOf(BusinessException.class);
    }
}
