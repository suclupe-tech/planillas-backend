package com.planillapro.backend.tregistro;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.planillapro.backend.plame.ArchivoPlame;
import com.planillapro.backend.trabajador.Trabajador;

/**
 * Archivos de importación del T-Registro (Anexo 3 de la Planilla Electrónica, SUNAT):
 * <ul>
 *   <li>Estructura 4 (.ide): datos personales del trabajador (41 campos).</li>
 *   <li>Estructura 5 (.tra): datos laborales (23 campos).</li>
 *   <li>Estructura 11 (.per): periodos (vínculo, tipo de trabajador, salud y pensión).</li>
 * </ul>
 * Nombre RP_RUC.ext, campos separados por "|", fechas dd/mm/aaaa.
 */
public final class ArchivoTRegistro {

    private static final String FIN_LINEA = "\r\n";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String CATEGORIA_TRABAJADOR = "1";

    private ArchivoTRegistro() {
    }

    public static String nombre(String ruc, String extension) {
        return "RP_" + ruc + "." + extension;
    }

    /** Datos que faltan para poder dar de alta al trabajador; vacío si está completo. */
    public static List<String> faltantesAlta(Trabajador t) {
        List<String> faltan = new ArrayList<>();
        if (!"01".equals(ArchivoPlame.tipoDocumento(t.getTipoDocumento()))) {
            faltan.add("solo se exporta DNI (CE/pasaporte requieren nacionalidad)");
        }
        if (t.getFechaNacimiento() == null) faltan.add("fecha de nacimiento");
        if (t.getSexo() == null) faltan.add("sexo");
        if (t.getCategoriaOcupacional() == null) faltan.add("categoría ocupacional");
        if (t.getOcupacionCodigo() == null) faltan.add("ocupación");
        if (t.getSituacionEducativa() == null) faltan.add("situación educativa");
        if (tipoContrato(t) == null) faltan.add("modalidad del contrato a plazo fijo");
        if (regimenPensionario(t) == null) faltan.add("AFP");
        if ("AFP".equals(t.getSistemaPension()) && vacio(t.getCuspp())) faltan.add("CUSPP");
        if (t.getFechaIngreso() == null) faltan.add("fecha de ingreso");
        return faltan;
    }

    /** Estructura 4. Para DNI, SUNAT reemplaza nombres, sexo y dirección con los datos de RENIEC. */
    public static String ide(Trabajador t) {
        String[] apellidos = apellidos(t.getApellidos());
        List<String> c = new ArrayList<>();
        c.add(ArchivoPlame.tipoDocumento(t.getTipoDocumento()));
        c.add(t.getNumeroDocumento());
        c.add("");                                   // país emisor (solo pasaporte)
        c.add(fecha(t.getFechaNacimiento()));
        c.add(apellidos[0]);
        c.add(apellidos[1]);
        c.add(t.getNombres().trim());
        c.add("F".equals(t.getSexo()) ? "2" : "1");
        c.add("");                                   // nacionalidad (solo CE/pasaporte)
        c.add("");                                   // larga distancia nacional (no vigente)
        c.add(telefono(t.getTelefono()));
        c.add(email(t.getEmail()));
        for (int i = 0; i < 28; i++) {
            c.add("");                               // direcciones 1 y 2: las completa RENIEC
        }
        c.add("1");                                  // centro asistencial EsSalud: dirección 1
        return linea(c);
    }

    /** Estructura 5. */
    public static String tra(Trabajador t, String regimenEmpresa) {
        boolean afp = "AFP".equals(t.getSistemaPension());
        List<String> c = new ArrayList<>();
        c.add(ArchivoPlame.tipoDocumento(t.getTipoDocumento()));
        c.add(t.getNumeroDocumento());
        c.add("");
        c.add(regimenLaboral(regimenEmpresa));
        c.add(t.getSituacionEducativa());
        c.add(t.getOcupacionCodigo());
        c.add(Boolean.TRUE.equals(t.getDiscapacidad()) ? "1" : "0");
        c.add(afp ? t.getCuspp().trim() : "");
        c.add("0");                                  // SCTR pensión: no tiene
        c.add(tipoContrato(t));
        c.add("0");                                  // jornada atípica
        c.add("PART_TIME".equals(t.getTipoContrato()) ? "0" : "1"); // jornada máxima
        c.add("0");                                  // horario nocturno
        c.add("0");                                  // sindicalizado
        c.add("1");                                  // periodicidad mensual
        c.add(monto(t.getSueldoBase()));
        c.add("1");                                  // situación: activo
        c.add("0");                                  // exonerado de quinta
        c.add("0");                                  // situación especial: ninguna
        c.add("1");                                  // tipo de pago: efectivo (sin .cta)
        c.add(categoria(t.getCategoriaOcupacional()));
        c.add("0");                                  // convenio para evitar doble tributación
        c.add("");                                   // RUC (solo CAS)
        return linea(c);
    }

    /** Estructura 11 de un alta: vínculo, tipo de trabajador, régimen de salud y pensionario. */
    public static String perAlta(Trabajador t) {
        String inicio = fecha(t.getFechaIngreso());
        return periodo(t, "1", inicio, "", "")
                + periodo(t, "2", inicio, "", tipoTrabajador(t.getCategoriaOcupacional()))
                + periodo(t, "3", inicio, "", "00")
                + periodo(t, "4", inicio, "", regimenPensionario(t));
    }

    /** Estructura 11 de una baja: cierra el vínculo con su motivo (Tabla 17). */
    public static String perBaja(Trabajador t) {
        return periodo(t, "1", fecha(t.getFechaIngreso()), fecha(t.getFechaCese()), motivoBaja(t.getMotivoCese()));
    }

    private static String periodo(Trabajador t, String tipoRegistro, String inicio, String fin, String indicador) {
        return linea(List.of(ArchivoPlame.tipoDocumento(t.getTipoDocumento()), t.getNumeroDocumento(), "",
                CATEGORIA_TRABAJADOR, tipoRegistro, inicio, fin, indicador, ""));
    }

    /** Tabla 33. */
    static String regimenLaboral(String regimenEmpresa) {
        return switch (regimenEmpresa == null ? "" : regimenEmpresa) {
            case "MICRO_EMPRESA" -> "16";
            case "PEQUENA_EMPRESA" -> "17";
            default -> "01";
        };
    }

    /** Tabla 12; null si es plazo fijo sin modalidad. */
    static String tipoContrato(Trabajador t) {
        return switch (t.getTipoContrato() == null ? "" : t.getTipoContrato()) {
            case "PART_TIME" -> "2";
            case "PLAZO_FIJO" -> t.getModalidadContrato();
            default -> "1";
        };
    }

    /** Tabla 11; null si es AFP sin nombre de AFP. */
    static String regimenPensionario(Trabajador t) {
        if (!"AFP".equals(t.getSistemaPension())) {
            return "02";
        }
        return switch (t.getAfp() == null ? "" : t.getAfp()) {
            case "INTEGRA" -> "21";
            case "PROFUTURO" -> "23";
            case "PRIMA" -> "24";
            case "HABITAT" -> "25";
            default -> null;
        };
    }

    /** Tabla 17; null si el motivo no tiene equivalente. */
    static String motivoBaja(String motivoCese) {
        return switch (motivoCese == null ? "" : motivoCese) {
            case "RENUNCIA" -> "01";
            case "DESPIDO", "DESPIDO_ARBITRARIO" -> "03";
            case "JUBILACION" -> "05";
            case "TERMINO_CONTRATO" -> "07";
            case "MUTUO_DISENSO" -> "08";
            case "FALLECIMIENTO" -> "09";
            default -> null;
        };
    }

    /** Tabla 24. */
    static String categoria(String categoria) {
        return switch (categoria) {
            case "EJECUTIVO" -> "01";
            case "OBRERO" -> "02";
            default -> "03";
        };
    }

    /** Tabla 8. */
    static String tipoTrabajador(String categoria) {
        return switch (categoria) {
            case "EJECUTIVO" -> "19";
            case "OBRERO" -> "20";
            default -> "21";
        };
    }

    /** Apellido paterno y materno; si hay más de dos palabras, el resto va al materno. */
    static String[] apellidos(String apellidos) {
        String limpio = apellidos == null ? "" : apellidos.trim().replaceAll("\\s+", " ");
        int espacio = limpio.indexOf(' ');
        return espacio < 0 ? new String[] {limpio, ""}
                : new String[] {limpio.substring(0, espacio), limpio.substring(espacio + 1)};
    }

    static String telefono(String telefono) {
        String digitos = telefono == null ? "" : telefono.replaceAll("\\D", "");
        return digitos.length() == 9 && digitos.startsWith("9") ? digitos : "";
    }

    static String email(String email) {
        return email == null || email.trim().length() > 50 ? "" : email.trim();
    }

    private static String monto(BigDecimal valor) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String fecha(LocalDate fecha) {
        return fecha == null ? "" : fecha.format(FECHA);
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }

    private static String linea(List<String> campos) {
        StringBuilder texto = new StringBuilder();
        for (String campo : campos) {
            // "|" no puede aparecer dentro de un campo.
            texto.append(campo == null ? "" : campo.replace('|', ' ')).append('|');
        }
        return texto.append(FIN_LINEA).toString();
    }
}
