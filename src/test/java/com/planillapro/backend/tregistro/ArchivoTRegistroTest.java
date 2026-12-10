package com.planillapro.backend.tregistro;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.declaracion.NombrePersona;
import com.planillapro.backend.trabajador.Trabajador;

class ArchivoTRegistroTest {

    private Trabajador completo() {
        Trabajador t = new Trabajador();
        t.setTipoDocumento("DNI");
        t.setNumeroDocumento("33333333");
        t.setNombres("Ana María");
        t.setApellidos("Pérez de la Cruz");
        t.setFechaNacimiento(LocalDate.of(1990, 5, 7));
        t.setSexo("F");
        t.setTelefono("987 654 321");
        t.setEmail("ana@test.com");
        t.setFechaIngreso(LocalDate.of(2027, 3, 1));
        t.setTipoContrato("INDETERMINADO");
        t.setSueldoBase(new BigDecimal("2500"));
        t.setSistemaPension("AFP");
        t.setAfp("PRIMA");
        t.setCuspp("123456ABCDE1");
        t.setCategoriaOcupacional("EMPLEADO");
        t.setOcupacionCodigo("241101");
        t.setSituacionEducativa("13");
        return t;
    }

    @Test
    void ideTiene41CamposConFechaYSexoSunat() {
        String linea = ArchivoTRegistro.ide(completo());
        assertThat(linea).endsWith("|\r\n");
        assertThat(linea.trim().split("\\|", -1)).hasSize(42); // 41 campos + vacío tras el último "|"
        assertThat(linea).startsWith("01|33333333||07/05/1990|Pérez|de la Cruz|Ana María|2|||987654321|ana@test.com|");
    }

    @Test
    void traTiene23CamposConCodigosDeTablas() {
        String linea = ArchivoTRegistro.tra(completo(), "PEQUENA_EMPRESA");
        assertThat(linea.trim().split("\\|", -1)).hasSize(24);
        assertThat(linea).isEqualTo("01|33333333||17|13|241101|0|123456ABCDE1|0|1|0|1|0|0|1|2500.00|1|0|0|1|03|0||\r\n");
    }

    @Test
    void perAltaDeclaraVinculoTipoSaludYPension() {
        assertThat(ArchivoTRegistro.perAlta(completo())).isEqualTo(
                "01|33333333||1|1|01/03/2027||||\r\n"
                        + "01|33333333||1|2|01/03/2027||21||\r\n"
                        + "01|33333333||1|3|01/03/2027||00||\r\n"
                        + "01|33333333||1|4|01/03/2027||24||\r\n");
    }

    @Test
    void perBajaCierraVinculoConMotivo() {
        Trabajador t = completo();
        t.setFechaCese(LocalDate.of(2027, 3, 15));
        t.setMotivoCese("RENUNCIA");
        assertThat(ArchivoTRegistro.perBaja(t)).isEqualTo("01|33333333||1|1|01/03/2027|15/03/2027|01||\r\n");
    }

    @Test
    void plazoFijoUsaModalidadYSinModalidadFalta() {
        Trabajador t = completo();
        t.setTipoContrato("PLAZO_FIJO");
        assertThat(ArchivoTRegistro.faltantesAlta(t)).containsExactly("modalidad del contrato a plazo fijo");
        t.setModalidadContrato("9");
        assertThat(ArchivoTRegistro.faltantesAlta(t)).isEmpty();
        assertThat(ArchivoTRegistro.tipoContrato(t)).isEqualTo("9");
    }

    @Test
    void listaLosDatosQueFaltan() {
        Trabajador t = completo();
        t.setSexo(null);
        t.setOcupacionCodigo(null);
        t.setCuspp(" ");
        t.setTipoDocumento("PASAPORTE");
        assertThat(ArchivoTRegistro.faltantesAlta(t)).containsExactly(
                "solo se exporta DNI (CE/pasaporte requieren nacionalidad)", "sexo", "ocupación", "CUSPP");
    }

    @Test
    void mapeosDeTablas() {
        assertThat(ArchivoTRegistro.regimenLaboral("GENERAL")).isEqualTo("01");
        assertThat(ArchivoTRegistro.regimenLaboral("MICRO_EMPRESA")).isEqualTo("16");
        assertThat(ArchivoTRegistro.motivoBaja("DESPIDO_ARBITRARIO")).isEqualTo("03");
        assertThat(ArchivoTRegistro.motivoBaja("TERMINO_CONTRATO")).isEqualTo("07");
        assertThat(ArchivoTRegistro.motivoBaja("OTRO")).isNull();
        assertThat(ArchivoTRegistro.tipoTrabajador("OBRERO")).isEqualTo("20");
        assertThat(ArchivoTRegistro.categoria("EJECUTIVO")).isEqualTo("01");
        assertThat(NombrePersona.separarApellidos("Quispe")).containsExactly("Quispe", "");
        assertThat(ArchivoTRegistro.telefono("01 4567890")).isEmpty();
    }
}
