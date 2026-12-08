package com.planillapro.backend.planilla.calculo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.shared.exception.BusinessException;

/**
 * Ejemplos calculados a mano con los parámetros de diciembre 2026:
 * RMV 1230, asignación 10 %, ONP 13 %, EsSalud 9 %, AFP aporte 10 %,
 * prima 1.37 %, tope de prima 12,732.70.
 */
class CalculadoraPlanillaTest {

    private final CalculadoraPlanilla calculadora = new CalculadoraPlanilla();

    @Test
    void onpConAsignacionFamiliarEnRegimenGeneral() {
        // Sueldo 2000 + asignación 123 = 2123
        Map<String, BigDecimal> r = calcular(datos("GENERAL", "ONP", null, null, true, "2000"), "0");

        assertThat(r).containsOnlyKeys("ASIGNACION_FAMILIAR", "ONP", "ESSALUD");
        assertThat(r.get("ASIGNACION_FAMILIAR")).isEqualByComparingTo("123.00");
        assertThat(r.get("ONP")).isEqualByComparingTo("275.99");       // 2123 x 13 %
        assertThat(r.get("ESSALUD")).isEqualByComparingTo("191.07");   // 2123 x 9 %
    }

    @Test
    void afpConComisionPorFlujo() {
        // Prima AFP, flujo 1.60 %, sueldo 3000
        Map<String, BigDecimal> r = calcular(datos("GENERAL", "AFP", "PRIMA", "FLUJO", false, "3000"), "1.60");

        assertThat(r).containsOnlyKeys("AFP_APORTE_OBLIGATORIO", "AFP_PRIMA_SEGURO", "AFP_COMISION", "ESSALUD");
        assertThat(r.get("AFP_APORTE_OBLIGATORIO")).isEqualByComparingTo("300.00");
        assertThat(r.get("AFP_PRIMA_SEGURO")).isEqualByComparingTo("41.10");
        assertThat(r.get("AFP_COMISION")).isEqualByComparingTo("48.00");
        assertThat(r.get("ESSALUD")).isEqualByComparingTo("270.00");
    }

    @Test
    void comisionMixtaNoDescuentaComisionDelSueldo() {
        Map<String, BigDecimal> r = calcular(datos("GENERAL", "AFP", "HABITAT", "MIXTA", false, "3000"), "0");

        assertThat(r).doesNotContainKey("AFP_COMISION");
        assertThat(r.get("AFP_APORTE_OBLIGATORIO")).isEqualByComparingTo("300.00");
    }

    @Test
    void primaDeSeguroRespetaElTope() {
        // Sueldo 20000: la prima se calcula sobre 12,732.70 → 174.44; el aporte sobre todo el sueldo
        Map<String, BigDecimal> r = calcular(datos("GENERAL", "AFP", "INTEGRA", "MIXTA", false, "20000"), "0");

        assertThat(r.get("AFP_PRIMA_SEGURO")).isEqualByComparingTo("174.44");
        assertThat(r.get("AFP_APORTE_OBLIGATORIO")).isEqualByComparingTo("2000.00");
    }

    @Test
    void essaludTieneComoBaseMinimaLaRmv() {
        // Sueldo 1000 (menor a la RMV): EsSalud sobre 1230 → 110.70; ONP sobre lo que gana
        Map<String, BigDecimal> r = calcular(datos("GENERAL", "ONP", null, null, false, "1000"), "0");

        assertThat(r.get("ESSALUD")).isEqualByComparingTo("110.70");
        assertThat(r.get("ONP")).isEqualByComparingTo("130.00");
    }

    @Test
    void pequenaEmpresaNoPagaAsignacionFamiliar() {
        Map<String, BigDecimal> r = calcular(datos("PEQUENA_EMPRESA", "ONP", null, null, true, "2000"), "0");

        assertThat(r).doesNotContainKey("ASIGNACION_FAMILIAR");
        assertThat(r.get("ONP")).isEqualByComparingTo("260.00");
    }

    @Test
    void microempresaTodaviaNoSeCalcula() {
        assertThatThrownBy(() -> calcular(datos("MICRO_EMPRESA", "ONP", null, null, false, "1500"), "0"))
                .isInstanceOf(BusinessException.class);
    }

    private Map<String, BigDecimal> calcular(DatosTrabajadorCalculo datos, String comisionAfp) {
        ParametrosCalculo parametros = new ParametrosCalculo(
                new BigDecimal("1230.00"),
                new BigDecimal("10"),
                new BigDecimal("13"),
                new BigDecimal("9"),
                new BigDecimal("10"),
                new BigDecimal("1.37"),
                new BigDecimal("12732.70"),
                new BigDecimal(comisionAfp)
        );

        List<LineaCalculo> lineas = calculadora.calcular(datos, parametros);

        return lineas.stream().collect(Collectors.toMap(LineaCalculo::conceptoCodigo, LineaCalculo::monto));
    }

    private DatosTrabajadorCalculo datos(
            String regimen,
            String sistema,
            String afp,
            String comision,
            boolean asignacion,
            String ingresos
    ) {
        return new DatosTrabajadorCalculo(
                regimen, sistema, afp, comision, asignacion,
                new BigDecimal(ingresos), new BigDecimal(ingresos)
        );
    }
}
