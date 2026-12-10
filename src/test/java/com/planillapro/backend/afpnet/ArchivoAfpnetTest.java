package com.planillapro.backend.afpnet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.trabajador.Trabajador;

class ArchivoAfpnetTest {

    private Trabajador trabajador() {
        Trabajador t = new Trabajador();
        t.setTipoDocumento("DNI");
        t.setNumeroDocumento("33333333");
        t.setApellidos("Peña Ramírez");
        t.setNombres("Ana María");
        t.setSistemaPension("AFP");
        t.setAfp("PRIMA");
        t.setCuspp("123456ABCDE1");
        return t;
    }

    private DeclaracionAfp.Afiliado afiliado(Trabajador t, String remuneracion, boolean inicio, boolean cese) {
        return new DeclaracionAfp.Afiliado(t, new BigDecimal(remuneracion), inicio, cese,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    @Test
    void lineaDe141PosicionesSegunLaGuiaDeAfpnet() {
        String linea = ArchivoAfpnet.linea(1, afiliado(trabajador(), "2500", false, false));

        assertThat(linea).hasSize(141);
        assertThat(linea.substring(0, 5)).isEqualTo("00001");                 // 1-5 secuencia
        assertThat(linea.substring(5, 17)).isEqualTo("123456ABCDE1");         // 6-17 CUSPP
        assertThat(linea.substring(17, 18)).isEqualTo("0");                   // 18 DNI
        assertThat(linea.substring(18, 38)).isEqualTo(String.format("%-20s", "33333333"));
        assertThat(linea.substring(38, 58)).isEqualTo(String.format("%-20s", "PEÑA"));
        assertThat(linea.substring(58, 78)).isEqualTo(String.format("%-20s", "RAMIREZ"));
        assertThat(linea.substring(78, 98)).isEqualTo(String.format("%-20s", "ANA MARIA"));
        assertThat(linea.substring(98, 102)).isEqualTo("SNN ");               // RL, inicio, cese, sin excepción
        assertThat(linea.substring(102, 111)).isEqualTo("000250000");         // 103-111 remuneración
        assertThat(linea.substring(111, 138)).isEqualTo("0".repeat(27));      // aportes voluntarios
        assertThat(linea.substring(138)).isEqualTo("NRI");                    // tipo de trabajo y AFP Prima
    }

    @Test
    void montoComoEnElEjemploDelManual() {
        assertThat(ArchivoAfpnet.monto(new BigDecimal("600.2"))).isEqualTo("000060020");
        assertThatThrownBy(() -> ArchivoAfpnet.monto(new BigDecimal("10000000"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inicioCeseYSinRemuneracion() {
        Trabajador t = trabajador();
        t.setCuspp(null);
        String linea = ArchivoAfpnet.linea(12, afiliado(t, "0", true, true));
        assertThat(linea.substring(0, 5)).isEqualTo("00012");
        assertThat(linea.substring(5, 17)).isBlank();
        assertThat(linea.substring(98, 102)).isEqualTo("SSSO");
    }

    @Test
    void codigosDeDocumentoYAfp() {
        assertThat(ArchivoAfpnet.tipoDocumento("CE")).isEqualTo("1");
        assertThat(ArchivoAfpnet.tipoDocumento("PASAPORTE")).isEqualTo("4");
        assertThat(ArchivoAfpnet.afp("HABITAT")).isEqualTo("HA");
        assertThat(ArchivoAfpnet.afp("INTEGRA")).isEqualTo("IN");
        assertThat(ArchivoAfpnet.afp("PROFUTURO")).isEqualTo("PR");
        Trabajador t = trabajador();
        t.setAfp(null);
        assertThat(ArchivoAfpnet.faltantes(t)).containsExactly("AFP no registrada");
    }

    @Test
    void textoConUnaLineaPorAfiliadoYFinDeLineaWindows() {
        String texto = ArchivoAfpnet.texto(List.of(
                afiliado(trabajador(), "100", false, false), afiliado(trabajador(), "200", false, false)));
        assertThat(texto.split("\r\n")).hasSize(2);
        assertThat(texto).startsWith("00001").contains("\r\n00002");
    }
}
