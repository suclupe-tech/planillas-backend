package com.planillapro.backend.cuenta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import com.planillapro.backend.shared.exception.BusinessException;

class PoliticaPasswordTest {

    private static final String[] ANA = {"ana.perez@empresa.pe", "Ana María", "Pérez Núñez"};

    @ParameterizedTest
    @ValueSource(strings = {"Girasol-Rojo-48", "mi casa tiene 3 gatos", "Ñandú2026verano", "7tortugas_azules"})
    void aceptaContrasenasRazonables(String password) {
        assertThatCode(() -> PoliticaPassword.validar(password, ANA)).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "corta1|al menos 10",
            "soloLetrasMuchas|letras y números",
            "12345678901234|letras y números",
            "' Girasol-Rojo-48'|espacios",
            "'Girasol-Rojo-48 '|espacios",
            "Password123|común",
            "planillapro123|común",
            "aaaaaaaaaa1|común",
            "maria-2026-azul|nombre",
            "perez1234567|nombre",
            "PEREZ-1234567|nombre",
            "nunez-ventas-77|nombre",
            "ana.perez-99xx|nombre"
    })
    void rechazaConMotivoClaro(String password, String motivo) {
        assertThatThrownBy(() -> PoliticaPassword.validar(password, ANA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(motivo);
    }

    @Test
    void rechazaNulaVaciaYCaracteresDeControl() {
        assertThatThrownBy(() -> PoliticaPassword.validar(null, ANA)).hasMessageContaining("obligatoria");
        assertThatThrownBy(() -> PoliticaPassword.validar("", ANA)).hasMessageContaining("obligatoria");
        assertThatThrownBy(() -> PoliticaPassword.validar("Girasol\u0000Rojo48", ANA)).hasMessageContaining("no permitidos");
        assertThatThrownBy(() -> PoliticaPassword.validar("Girasol\nRojo48", ANA)).hasMessageContaining("no permitidos");
    }

    @Test
    void cuentaBytesNoCaracteresParaElLimiteDeBcrypt() {
        // Cada "ñ" ocupa 2 bytes: 31 "ñ" + 10 ASCII = 41 caracteres pero 72 bytes, justo el límite.
        String limite = "ñ".repeat(31) + "bcdefghi12";
        assertThat(limite.getBytes(java.nio.charset.StandardCharsets.UTF_8)).hasSize(72);
        assertThatCode(() -> PoliticaPassword.validar(limite, ANA)).doesNotThrowAnyException();

        String excede = "ñ".repeat(32) + "bcdefghi12";   // 42 caracteres, 74 bytes
        assertThatThrownBy(() -> PoliticaPassword.validar(excede, ANA)).hasMessageContaining("72 bytes");
        assertThatThrownBy(() -> PoliticaPassword.validar("a1".repeat(40), ANA)).hasMessageContaining("72 bytes");
    }

    @Test
    void unEmojiCuentaComoUnCaracterYNoSeAceptaPartido() {
        // 9 caracteres visibles (el emoji ocupa 2 "char" en Java): no llega al mínimo.
        assertThatThrownBy(() -> PoliticaPassword.validar("Gato1234\uD83D\uDE00", ANA))
                .hasMessageContaining("al menos 10");
        assertThatCode(() -> PoliticaPassword.validar("Gato12345\uD83D\uDE00", ANA)).doesNotThrowAnyException();
        // Emoji partido (surrogate suelto): en UTF-8 se volvería "?" y cambiaría la contraseña.
        assertThatThrownBy(() -> PoliticaPassword.validar("Gato123456\uD83D", ANA))
                .hasMessageContaining("no permitidos");
    }
}
