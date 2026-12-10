package com.planillapro.backend.plame;

import com.planillapro.backend.declaracion.PlanillasDelMes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.periodo.PeriodoPlanilla;

class ArchivoPlameTest {

    private static ArchivoPlame.LineaRem linea(String codigo, String monto) {
        return new ArchivoPlame.LineaRem("01", "12345678", codigo, new BigDecimal(monto));
    }

    @Test
    void remSumaMismoCodigoYOmiteLoQuePlameCalcula() {
        String rem = ArchivoPlame.rem(List.of(
                linea("0121", "2000"),
                linea("0118", "500.5"),
                linea("0118", "250"),
                linea("0607", "260"),   // ONP: lo calcula PLAME
                linea("0804", "180"),   // EsSalud: lo calcula PLAME
                linea("0605", "0")));
        assertThat(rem).isEqualTo(
                "01|12345678|0121|2000.00|2000.00|\r\n"
                        + "01|12345678|0118|750.50|750.50|\r\n");
    }

    @Test
    void jorEnHorasYMinutos() {
        String jor = ArchivoPlame.jor(List.of(new ArchivoPlame.LineaJor("01", "12345678", 20 * 8 * 60, 390)));
        assertThat(jor).isEqualTo("01|12345678|160|0|6|30|\r\n");
    }

    @Test
    void nombreConFormularioAnioMesYRuc() {
        assertThat(ArchivoPlame.nombre("20123456789", 2027, 3, "rem")).isEqualTo("0601202703" + "20123456789.rem");
    }

    @Test
    void tiposDeDocumentoDeLaTabla3() {
        assertThat(ArchivoPlame.tipoDocumento("DNI")).isEqualTo("01");
        assertThat(ArchivoPlame.tipoDocumento("CE")).isEqualTo("04");
        assertThat(ArchivoPlame.tipoDocumento("PASAPORTE")).isEqualTo("07");
        assertThat(ArchivoPlame.tipoDocumento("RUC")).isNull();
    }

    private static PeriodoPlanilla periodo(String tipo, LocalDate fin) {
        PeriodoPlanilla p = new PeriodoPlanilla();
        p.setTipo(tipo);
        p.setFechaFin(fin);
        return p;
    }

    @Test
    void mesDePagoDeCadaPlanilla() {
        assertThat(PlanillasDelMes.mesDePago(periodo("GRATIFICACION", LocalDate.of(2027, 6, 30)))).isEqualTo(YearMonth.of(2027, 7));
        assertThat(PlanillasDelMes.mesDePago(periodo("GRATIFICACION", LocalDate.of(2027, 12, 31)))).isEqualTo(YearMonth.of(2027, 12));
        assertThat(PlanillasDelMes.mesDePago(periodo("CTS", LocalDate.of(2027, 4, 30)))).isEqualTo(YearMonth.of(2027, 5));
        assertThat(PlanillasDelMes.mesDePago(periodo("CTS", LocalDate.of(2027, 10, 31)))).isEqualTo(YearMonth.of(2027, 11));
        assertThat(PlanillasDelMes.mesDePago(periodo("LIQUIDACION", LocalDate.of(2027, 3, 15)))).isEqualTo(YearMonth.of(2027, 3));
    }
}
