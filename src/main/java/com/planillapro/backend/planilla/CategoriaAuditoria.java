package com.planillapro.backend.planilla;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agrupa las acciones de la auditoría en categorías para filtrarlas, y da un texto legible
 * de cada una (se usa en el CSV). El frontend muestra las mismas categorías.
 */
public final class CategoriaAuditoria {

    public static final String CALCULO = "calculo";
    public static final String MANUAL = "manual";
    public static final String DESCARGA = "descarga";
    public static final String ACCESOS = "accesos";
    public static final String TRABAJADORES = "trabajadores";
    /** Lo que cambia las horas pagables: asistencias, importación del huellero, horario y feriados. */
    public static final String ASISTENCIA = "asistencia";

    private record Info(String categoria, String texto) { }

    private static final Map<String, Info> ACCIONES = new LinkedHashMap<>();

    static {
        ACCIONES.put("GENERAR_PLANILLA", new Info(CALCULO, "Calculó la planilla"));
        ACCIONES.put("CERRAR_PLANILLA", new Info(CALCULO, "Cerró la planilla"));
        ACCIONES.put("CREAR_DETALLE", new Info(MANUAL, "Agregó un concepto"));
        ACCIONES.put("ACTUALIZAR_DETALLE", new Info(MANUAL, "Modificó un concepto"));
        ACCIONES.put("ELIMINAR_DETALLE", new Info(MANUAL, "Eliminó un concepto"));
        ACCIONES.put("DESCARGAR_BOLETA_PDF", new Info(DESCARGA, "Descargó una boleta"));
        ACCIONES.put("DESCARGAR_REPORTE_PLANILLA_PDF", new Info(DESCARGA, "Descargó el reporte PDF"));
        ACCIONES.put("DESCARGAR_REPORTE_PLANILLA_EXCEL", new Info(DESCARGA, "Descargó el reporte Excel"));
        ACCIONES.put("CREAR_USUARIO", new Info(ACCESOS, "Creó un usuario"));
        ACCIONES.put("ACTUALIZAR_USUARIO", new Info(ACCESOS, "Editó un usuario"));
        ACCIONES.put("CAMBIAR_ROL_USUARIO", new Info(ACCESOS, "Cambió un rol"));
        ACCIONES.put("DESACTIVAR_USUARIO", new Info(ACCESOS, "Desactivó un usuario"));
        ACCIONES.put("ACTIVAR_USUARIO", new Info(ACCESOS, "Reactivó un usuario"));
        ACCIONES.put("RESTABLECER_PASSWORD", new Info(ACCESOS, "Cambió una contraseña"));
        ACCIONES.put("CAMBIAR_DATOS_PAGO", new Info(TRABAJADORES, "Cambió datos de pago de un trabajador"));
        ACCIONES.put("DAR_DE_BAJA_TRABAJADOR", new Info(TRABAJADORES, "Dio de baja a un trabajador"));
        ACCIONES.put("REACTIVAR_TRABAJADOR", new Info(TRABAJADORES, "Reactivó a un trabajador"));
        ACCIONES.put("CAMBIAR_MI_PASSWORD", new Info(ACCESOS, "Cambió su propia contraseña"));
        ACCIONES.put("CREAR_ASISTENCIA", new Info(ASISTENCIA, "Registró una asistencia"));
        ACCIONES.put("EDITAR_ASISTENCIA", new Info(ASISTENCIA, "Editó una asistencia"));
        ACCIONES.put("ELIMINAR_ASISTENCIA", new Info(ASISTENCIA, "Eliminó una asistencia"));
        ACCIONES.put("IMPORTAR_ASISTENCIA", new Info(ASISTENCIA, "Importó asistencias del huellero"));
        ACCIONES.put("CAMBIAR_HORARIO", new Info(ASISTENCIA, "Cambió el horario"));
        ACCIONES.put("CANCELAR_HORARIO_PROGRAMADO", new Info(ASISTENCIA, "Canceló un cambio de horario programado"));
        ACCIONES.put("AGREGAR_FERIADO", new Info(ASISTENCIA, "Agregó un feriado"));
        ACCIONES.put("QUITAR_FERIADO", new Info(ASISTENCIA, "Quitó un feriado"));
    }

    private CategoriaAuditoria() {
    }

    public static boolean existe(String categoria) {
        return ACCIONES.values().stream().anyMatch(i -> i.categoria().equals(categoria));
    }

    public static List<String> acciones(String categoria) {
        return ACCIONES.entrySet().stream()
                .filter(e -> e.getValue().categoria().equals(categoria))
                .map(Map.Entry::getKey)
                .toList();
    }

    /** Categoría de una acción; las desconocidas cuentan como cálculo. */
    public static String de(String accion) {
        Info info = ACCIONES.get(accion);
        return info == null ? CALCULO : info.categoria();
    }

    public static String texto(String accion) {
        Info info = ACCIONES.get(accion);
        return info == null ? accion : info.texto();
    }
}
