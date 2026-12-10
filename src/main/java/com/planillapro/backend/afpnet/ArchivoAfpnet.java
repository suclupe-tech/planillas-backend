package com.planillapro.backend.afpnet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.List;

import com.planillapro.backend.declaracion.NombrePersona;
import com.planillapro.backend.trabajador.Trabajador;

/**
 * Archivo de texto de la planilla de aportes para AFPnet (Guía rápida para Empleadores,
 * actualización 20.08.26, punto 5.1). Ancho fijo: 141 posiciones por trabajador.
 * <pre>
 *  1  Nº secuencia         9(5)        10 Cese RL           A(1) S/N
 *  2  CUSPP                A(12)       11 Excepción aportar A(1) espacio = aporta
 *  3  Tipo documento       9(1)        12 Remuneración aseg 9(7)9(2) sin punto
 *  4  Nº documento         A(20)       13-15 Aportes voluntarios 9(7)9(2)
 *  5-7 Ap. paterno, materno, nombres A(20)   16 Tipo de trabajo A(1) N = normal
 *  8  Relación laboral     A(1) S/N    17 AFP               A(2)
 *  9  Inicio RL            A(1) S/N
 * </pre>
 */
public final class ArchivoAfpnet {

    public static final int LONGITUD_LINEA = 141;
    private static final String FIN_LINEA = "\r\n";
    private static final String TIPO_TRABAJO_NORMAL = "N";
    private static final String SIN_REMUNERACION = "O";

    private ArchivoAfpnet() {
    }

    public static String nombre(String ruc, int anio, int mes) {
        return "AFPNET_" + ruc + "_" + anio + String.format("%02d", mes) + ".txt";
    }

    /** Contenido del archivo; los afiliados deben venir ya validados (ver {@link #faltantes}). */
    public static String texto(List<DeclaracionAfp.Afiliado> afiliados) {
        StringBuilder texto = new StringBuilder();
        int secuencia = 0;
        for (DeclaracionAfp.Afiliado a : afiliados) {
            texto.append(linea(++secuencia, a)).append(FIN_LINEA);
        }
        return texto.toString();
    }

    static String linea(int secuencia, DeclaracionAfp.Afiliado a) {
        Trabajador t = a.trabajador();
        String[] apellidos = NombrePersona.separarApellidos(t.getApellidos());
        boolean conRemuneracion = a.remuneracionAsegurable().signum() > 0;
        String linea = numero(secuencia, 5)
                + texto(t.getCuspp(), 12)
                + tipoDocumento(t.getTipoDocumento())
                + texto(t.getNumeroDocumento(), 20)
                + texto(apellidos[0], 20)
                + texto(apellidos[1], 20)
                + texto(t.getNombres(), 20)
                + "S"                                       // relación laboral vigente en el mes
                + (a.inicioRelacionLaboral() ? "S" : "N")
                + (a.ceseRelacionLaboral() ? "S" : "N")
                + (conRemuneracion ? " " : SIN_REMUNERACION)
                + monto(a.remuneracionAsegurable())
                + monto(BigDecimal.ZERO)                    // aporte voluntario con fin previsional
                + monto(BigDecimal.ZERO)                    // aporte voluntario sin fin previsional
                + monto(BigDecimal.ZERO)                    // aporte voluntario del empleador
                + TIPO_TRABAJO_NORMAL
                + afp(t.getAfp());
        if (linea.length() != LONGITUD_LINEA) {
            throw new IllegalStateException("Línea AFPnet de " + linea.length() + " posiciones");
        }
        return linea;
    }

    /** Lo que impide declarar al afiliado; vacío si se puede. */
    public static List<String> faltantes(Trabajador t) {
        if (tipoDocumento(t.getTipoDocumento()) == null) {
            return List.of("tipo de documento " + t.getTipoDocumento() + " no admitido por AFPnet");
        }
        if (afp(t.getAfp()) == null) {
            return List.of("AFP no registrada");
        }
        return List.of();
    }

    /** Tipo de documento de AFPnet (distinto de la Tabla 3 de SUNAT). */
    static String tipoDocumento(String tipo) {
        return switch (tipo == null ? "" : tipo.trim().toUpperCase()) {
            case "DNI" -> "0";
            case "CE", "CARNET DE EXTRANJERIA", "CARNÉ DE EXTRANJERÍA" -> "1";
            case "PASAPORTE" -> "4";
            default -> null;
        };
    }

    static String afp(String afp) {
        return switch (afp == null ? "" : afp) {
            case "HABITAT" -> "HA";
            case "INTEGRA" -> "IN";
            case "PROFUTURO" -> "PR";
            case "PRIMA" -> "RI";
            default -> null;
        };
    }

    /** 9(7).9(2) sin punto: 600.20 → 000060020. */
    static String monto(BigDecimal valor) {
        long centimos = valor.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
        if (centimos < 0 || centimos > 999_999_999L) {
            throw new IllegalArgumentException("Monto fuera del formato AFPnet: " + valor);
        }
        return numero(centimos, 9);
    }

    private static String numero(long valor, int longitud) {
        return String.format("%0" + longitud + "d", valor);
    }

    /** Alfanumérico alineado a la izquierda, en mayúsculas, sin tildes (la Ñ se mantiene). */
    static String texto(String valor, int longitud) {
        String limpio = valor == null ? "" : valor.trim().toUpperCase().replace('|', ' ');
        limpio = Normalizer.normalize(limpio.replace("Ñ", "\u0000"), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace("\u0000", "Ñ");
        if (limpio.length() > longitud) {
            limpio = limpio.substring(0, longitud);
        }
        return String.format("%-" + longitud + "s", limpio);
    }
}
