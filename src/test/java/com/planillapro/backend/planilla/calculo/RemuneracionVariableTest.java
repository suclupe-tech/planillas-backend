package com.planillapro.backend.planilla.calculo;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class RemuneracionVariableTest {

    private static List<BigDecimal> montos(String... valores) {
        return java.util.Arrays.stream(valores).map(BigDecimal::new).toList();
    }

    @Test
    void cadaConceptoSeEvaluaPorSeparado() {
        // Comisiones en 4 meses: entran (1,200 ÷ 6). Horas extra en 2 meses: no entran.
        RemuneracionVariable.Promedio p = RemuneracionVariable.promedio(Map.of(
                "Comisiones", montos("300", "300", "300", "300"),
                "Horas extra", montos("90", "120")));

        assertThat(p.total()).isEqualByComparingTo("200.00");
        assertThat(p.porConcepto()).containsOnlyKeys("Comisiones");
        assertThat(p.detalle()).isEqualTo("Comisiones 200.00");
    }

    @Test
    void sinVariables_ceroSinErrores() {
        assertThat(RemuneracionVariable.promedio(Map.of()).total()).isZero();
        assertThat(RemuneracionVariable.promedio(null).total()).isZero();
    }

    @Test
    void gratificacion_incluyePromedioDeComisiones() {
        CalculadoraGratificacion calc = new CalculadoraGratificacion();
        List<LineaCalculo> lineas = calc.calcular(
                new CalculadoraGratificacion.DatosGratificacion("GENERAL", new BigDecimal("2000"), false,
                        LocalDate.of(2020, 1, 1), LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 31),
                        Map.of("Comisiones", montos("600", "600", "600"))),
                new CalculadoraGratificacion.ParametrosGratificacion(new BigDecimal("1130"), new BigDecimal("10"),
                        new BigDecimal("9")));

        // 2,000 + 1,800 ÷ 6 = 2,300
        assertThat(lineas.get(0).monto()).isEqualByComparingTo("2300.00");
        assertThat(lineas.get(0).observacion()).contains("incluye prom. Comisiones 300.00");
    }
}
