package com.planillapro.backend.shared.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Convierte un monto a letras, como se escribe en boletas y recibos:
 * 2282.79 → "DOS MIL DOSCIENTOS OCHENTA Y DOS CON 79/100 SOLES".
 */
public final class MontoEnLetras {

    private static final String[] UNIDADES = {
            "", "UNO", "DOS", "TRES", "CUATRO", "CINCO", "SEIS", "SIETE", "OCHO", "NUEVE",
            "DIEZ", "ONCE", "DOCE", "TRECE", "CATORCE", "QUINCE", "DIECISÉIS", "DIECISIETE",
            "DIECIOCHO", "DIECINUEVE", "VEINTE", "VEINTIUNO", "VEINTIDÓS", "VEINTITRÉS",
            "VEINTICUATRO", "VEINTICINCO", "VEINTISÉIS", "VEINTISIETE", "VEINTIOCHO", "VEINTINUEVE"
    };

    private static final String[] DECENAS = {
            "", "", "", "TREINTA", "CUARENTA", "CINCUENTA", "SESENTA", "SETENTA", "OCHENTA", "NOVENTA"
    };

    private static final String[] CENTENAS = {
            "", "CIENTO", "DOSCIENTOS", "TRESCIENTOS", "CUATROCIENTOS", "QUINIENTOS",
            "SEISCIENTOS", "SETECIENTOS", "OCHOCIENTOS", "NOVECIENTOS"
    };

    private MontoEnLetras() {
    }

    public static String convertir(BigDecimal monto) {
        if (monto == null) {
            monto = BigDecimal.ZERO;
        }

        BigDecimal redondeado = monto.abs().setScale(2, RoundingMode.HALF_UP);
        long entero = redondeado.longValue();
        int centimos = redondeado.remainder(BigDecimal.ONE).movePointRight(2).intValue();

        String letras = entero == 0 ? "CERO" : enteros(entero);

        return String.format("%s CON %02d/100 SOLES", letras, centimos);
    }

    private static String enteros(long n) {
        if (n >= 1_000_000) {
            long millones = n / 1_000_000;
            long resto = n % 1_000_000;
            String texto = millones == 1 ? "UN MILLÓN" : apocopar(enteros(millones)) + " MILLONES";
            return resto == 0 ? texto : texto + " " + enteros(resto);
        }

        if (n >= 1000) {
            long miles = n / 1000;
            long resto = n % 1000;
            String texto = miles == 1 ? "MIL" : apocopar(hastaMil((int) miles)) + " MIL";
            return resto == 0 ? texto : texto + " " + hastaMil((int) resto);
        }

        return hastaMil((int) n);
    }

    /** 1 a 999. */
    private static String hastaMil(int n) {
        if (n == 100) {
            return "CIEN";
        }

        int centena = n / 100;
        int resto = n % 100;

        String texto = CENTENAS[centena];

        if (resto == 0) {
            return texto;
        }

        String restoTexto;
        if (resto < 30) {
            restoTexto = UNIDADES[resto];
        } else {
            int decena = resto / 10;
            int unidad = resto % 10;
            restoTexto = DECENAS[decena] + (unidad > 0 ? " Y " + UNIDADES[unidad] : "");
        }

        return texto.isEmpty() ? restoTexto : texto + " " + restoTexto;
    }

    /** "VEINTIUNO MIL" → "VEINTIÚN MIL", "UNO MIL" → "UN MIL". */
    private static String apocopar(String texto) {
        if (texto.endsWith("VEINTIUNO")) {
            return texto.substring(0, texto.length() - "VEINTIUNO".length()) + "VEINTIÚN";
        }
        if (texto.endsWith("UNO")) {
            return texto.substring(0, texto.length() - 3) + "UN";
        }
        return texto;
    }
}
