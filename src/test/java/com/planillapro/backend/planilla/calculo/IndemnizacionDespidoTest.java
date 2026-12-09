package com.planillapro.backend.planilla.calculo;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class IndemnizacionDespidoTest {

    private static LineaCalculo calcular(String regimen, boolean plazoFijo, String rem,
                                         String ingreso, String cese, String finContrato) {
        return IndemnizacionDespido.calcular(regimen, plazoFijo, new BigDecimal(rem), LocalDate.parse(ingreso),
                LocalDate.parse(cese), finContrato == null ? null : LocalDate.parse(finContrato));
    }

    @Test
    void general_unaRemuneracionYMediaPorAnio_conDozavosYTreintavos() {
        // 3 años 0 meses 10 días: 3,000 × 3 + 3,000 × 10/360
        LineaCalculo l = calcular("GENERAL", false, "2000", "2024-03-01", "2027-03-10", null);
        assertThat(l.monto()).isEqualByComparingTo("9083.33");
        assertThat(l.observacion()).startsWith("3 años 0 meses 10 días de servicio");
    }

    @Test
    void general_topeDoceRemuneraciones() {
        LineaCalculo l = calcular("GENERAL", false, "2000", "2015-01-01", "2026-12-31", null);
        assertThat(l.monto()).isEqualByComparingTo("24000.00");
        assertThat(l.observacion()).contains("tope 24,000.00");
    }

    @Test
    void plazoFijo_unaRemuneracionYMediaPorMesQueFaltaba() {
        LineaCalculo l = calcular("GENERAL", true, "2000", "2026-01-01", "2026-06-30", "2026-12-31");
        assertThat(l.monto()).isEqualByComparingTo("18000.00");
        assertThat(l.observacion()).contains("faltaban 6 meses 0 días");
    }

    @Test
    void dentroDelPeriodoDePrueba_noCorresponde() {
        assertThat(calcular("GENERAL", false, "2000", "2026-01-01", "2026-03-30", null)).isNull();
        assertThat(calcular("GENERAL", false, "2000", "2026-01-01", "2026-03-31", null)).isNotNull();
    }

    @Test
    void pequenaEmpresa_veinteRemuneracionesDiariasPorAnio() {
        // 2 años 6 meses = 30 dozavos: 50 × 20 × 30/12
        LineaCalculo l = calcular("PEQUENA_EMPRESA", false, "1500", "2024-01-01", "2026-06-30", null);
        assertThat(l.monto()).isEqualByComparingTo("2500.00");
    }

    @Test
    void microempresa_topeNoventaRemuneracionesDiarias() {
        LineaCalculo l = calcular("MICRO_EMPRESA", false, "1200", "2014-01-01", "2025-12-31", null);
        assertThat(l.monto()).isEqualByComparingTo("3600.00");
    }
}
