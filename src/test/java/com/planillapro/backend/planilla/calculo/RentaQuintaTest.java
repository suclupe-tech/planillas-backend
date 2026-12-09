package com.planillapro.backend.planilla.calculo;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;

class RentaQuintaTest {

    private static final BigDecimal UIT = new BigDecimal("5500");

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void escalaProgresivaPorTramos() {
        // 101,500: 27,500 × 8 % + 74,000 × 14 %
        assertThat(RentaQuinta.impuestoAnual(bd("101500"), UIT)).isEqualByComparingTo("12560.00");
        // 300,000: 2,200 + 11,550 + 14,025 + 11,000 + 52,500 × 30 %
        assertThat(RentaQuinta.impuestoAnual(bd("300000"), UIT)).isEqualByComparingTo("54525.00");
        assertThat(RentaQuinta.impuestoAnual(bd("-10"), UIT)).isEqualByComparingTo("0");
    }

    @Test
    void eneroProyectaDoceSueldosYDosGratificaciones() {
        // 10,000 × 12 + 20,000 = 140,000 − 38,500 = 101,500 → 12,560 ÷ 12
        LineaCalculo linea = RentaQuinta.calcular(new RentaQuinta.Datos(1, UIT, bd("10000"), bd("10000"),
                BigDecimal.ZERO, BigDecimal.ZERO, bd("20000"), Map.of()));
        assertThat(linea.monto()).isEqualByComparingTo("1046.67");
    }

    @Test
    void abrilRestaLoRetenidoDeEneroAMarzoYDividePorNueve() {
        LineaCalculo linea = RentaQuinta.calcular(new RentaQuinta.Datos(4, UIT, bd("10000"), bd("10000"),
                BigDecimal.ZERO, bd("30000"), bd("20000"),
                Map.of(1, bd("1046.67"), 2, bd("1046.67"), 3, bd("1046.67"))));
        assertThat(linea.monto()).isEqualByComparingTo("1046.67");
    }

    @Test
    void elIngresoExtraordinarioSeRetieneCompletoEnElMes() {
        // Con un bono de 5,000: impuesto 13,260 − 12,560 = 700 adicional
        LineaCalculo linea = RentaQuinta.calcular(new RentaQuinta.Datos(1, UIT, bd("10000"), bd("10000"),
                bd("5000"), BigDecimal.ZERO, bd("20000"), Map.of()));
        assertThat(linea.monto()).isEqualByComparingTo("1746.67");
    }

    @Test
    void diciembreAjustaContraTodoLoRetenido() {
        // Año completo de 10,000: impuesto 12,560; retenido 11,000 → diciembre 1,560
        LineaCalculo linea = RentaQuinta.calcular(new RentaQuinta.Datos(12, UIT, bd("10000"), bd("10000"),
                BigDecimal.ZERO, bd("130000"), BigDecimal.ZERO, Map.of(11, bd("11000"))));
        assertThat(linea.monto()).isEqualByComparingTo("1560.00");
    }

    @Test
    void sinRetencionSiNoSuperaSieteUit() {
        assertThat(RentaQuinta.calcular(new RentaQuinta.Datos(1, UIT, bd("2000"), bd("2000"),
                BigDecimal.ZERO, BigDecimal.ZERO, bd("4000"), Map.of()))).isNull();
    }

    @Test
    void ceseCalculaSobreLoPercibidoSinProyectar() {
        assertThat(RentaQuinta.calcularCese(bd("100000"), UIT, bd("3000")).monto()).isEqualByComparingTo("3960.00");
        assertThat(RentaQuinta.calcularCese(bd("50000"), UIT, bd("3000"))).isNull();
    }

    @Test
    void divisoresDelReglamento() {
        int[] divisores = {12, 12, 12, 9, 8, 8, 8, 5, 4, 4, 4, 1};
        for (int mes = 1; mes <= 12; mes++) {
            assertThat(RentaQuinta.divisor(mes)).as("mes " + mes).isEqualTo(divisores[mes - 1]);
        }
    }
}
