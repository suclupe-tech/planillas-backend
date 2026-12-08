package com.planillapro.backend.shared.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MontoEnLetrasTest {

    private String letras(String monto) {
        return MontoEnLetras.convertir(new BigDecimal(monto));
    }

    @Test
    void montosDeBoleta() {
        assertThat(letras("2282.79")).isEqualTo("DOS MIL DOSCIENTOS OCHENTA Y DOS CON 79/100 SOLES");
        assertThat(letras("1772.60")).isEqualTo("MIL SETECIENTOS SETENTA Y DOS CON 60/100 SOLES");
        assertThat(letras("908.33")).isEqualTo("NOVECIENTOS OCHO CON 33/100 SOLES");
    }

    @Test
    void casosEspeciales() {
        assertThat(letras("0")).isEqualTo("CERO CON 00/100 SOLES");
        assertThat(letras("100")).isEqualTo("CIEN CON 00/100 SOLES");
        assertThat(letras("101")).isEqualTo("CIENTO UNO CON 00/100 SOLES");
        assertThat(letras("1000")).isEqualTo("MIL CON 00/100 SOLES");
        assertThat(letras("21000")).isEqualTo("VEINTIÚN MIL CON 00/100 SOLES");
        assertThat(letras("31000")).isEqualTo("TREINTA Y UN MIL CON 00/100 SOLES");
        assertThat(letras("100000")).isEqualTo("CIEN MIL CON 00/100 SOLES");
        assertThat(letras("1000000")).isEqualTo("UN MILLÓN CON 00/100 SOLES");
        assertThat(letras("2500000.5")).isEqualTo("DOS MILLONES QUINIENTOS MIL CON 50/100 SOLES");
        assertThat(letras("16.005")).isEqualTo("DIECISÉIS CON 01/100 SOLES");
    }
}
