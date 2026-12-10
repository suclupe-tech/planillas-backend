package com.planillapro.backend.declaracion;

/** Apellidos como los piden las declaraciones (SUNAT y AFPnet): paterno y materno por separado. */
public final class NombrePersona {

    private NombrePersona() {
    }

    /** Apellido paterno y materno; si hay más de dos palabras, el resto va al materno. */
    public static String[] separarApellidos(String apellidos) {
        String limpio = apellidos == null ? "" : apellidos.trim().replaceAll("\\s+", " ");
        int espacio = limpio.indexOf(' ');
        return espacio < 0 ? new String[] {limpio, ""}
                : new String[] {limpio.substring(0, espacio), limpio.substring(espacio + 1)};
    }
}
