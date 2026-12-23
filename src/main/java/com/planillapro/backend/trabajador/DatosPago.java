package com.planillapro.backend.trabajador;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Los datos del trabajador que cambian cuánto se le paga (incluidas las fechas que definen la liquidación). Se toma una foto antes y otra después de
 * editarlo, y las diferencias quedan en la auditoría (quién las cambió y cuándo).
 */
record DatosPago(java.time.LocalDate fechaIngreso, java.time.LocalDate fechaCese, BigDecimal sueldoBase, Boolean asignacionFamiliar, String sistemaPension, String afp,
                 String tipoComisionAfp, String excepcionDescanso, String exclusionJornada) {

    private static final Map<String, String> TEXTOS = Map.ofEntries(
            Map.entry("FAMILIAR", "familiar del empleador"),
            Map.entry("DIRECCION", "dirección"),
            Map.entry("CONFIANZA", "confianza sin control de horario"),
            Map.entry("SIN_FISCALIZACION", "sin fiscalización inmediata"),
            Map.entry("PARTICIPACION_TARIFA", "cobra 30 % o más de la tarifa"),
            Map.entry("INTERMITENTE", "intermitente"));

    static DatosPago de(Trabajador t) {
        return new DatosPago(t.getFechaIngreso(), t.getFechaCese(), t.getSueldoBase(), t.getTieneAsignacionFamiliar(), t.getSistemaPension(), t.getAfp(),
                t.getTipoComisionAfp(), t.getExcepcionDescanso(), t.getExclusionJornada());
    }

    /** Las diferencias en texto ("Sueldo: 1500.00 → 1800.00; ..."), o vacío si no cambió nada. */
    String cambiosHacia(DatosPago nuevo) {
        List<String> cambios = new ArrayList<>();
        if (!Objects.equals(fechaIngreso, nuevo.fechaIngreso)) {
            cambios.add("Ingreso: " + fecha(fechaIngreso) + " → " + fecha(nuevo.fechaIngreso));
        }
        if (!Objects.equals(fechaCese, nuevo.fechaCese)) {
            cambios.add("Cese: " + fecha(fechaCese) + " → " + fecha(nuevo.fechaCese));
        }
        if (sueldoBase == null || nuevo.sueldoBase == null
                ? !Objects.equals(sueldoBase, nuevo.sueldoBase)
                : sueldoBase.compareTo(nuevo.sueldoBase) != 0) {
            cambios.add("Sueldo: " + monto(sueldoBase) + " → " + monto(nuevo.sueldoBase));
        }
        if (Boolean.TRUE.equals(asignacionFamiliar) != Boolean.TRUE.equals(nuevo.asignacionFamiliar)) {
            cambios.add("Asignación familiar: " + siNo(asignacionFamiliar) + " → " + siNo(nuevo.asignacionFamiliar));
        }
        String pension = pension(), pensionNueva = nuevo.pension();
        if (!pension.equals(pensionNueva)) {
            cambios.add("Pensión: " + pension + " → " + pensionNueva);
        }
        if (!Objects.equals(excepcionDescanso, nuevo.excepcionDescanso)) {
            cambios.add("Sin recargo por descanso (art. 5): " + texto(excepcionDescanso) + " → "
                    + texto(nuevo.excepcionDescanso));
        }
        if (!Objects.equals(exclusionJornada, nuevo.exclusionJornada)) {
            cambios.add("Sin horas extra (fuera de jornada máxima): " + texto(exclusionJornada) + " → "
                    + texto(nuevo.exclusionJornada));
        }
        return String.join("; ", cambios);
    }

    /** Si cambia el ingreso o el cese (definen CTS, vacaciones y gratificaciones). */
    boolean cambianLasFechas(DatosPago nuevo) {
        return !Objects.equals(fechaIngreso, nuevo.fechaIngreso) || !Objects.equals(fechaCese, nuevo.fechaCese);
    }

    /** Lo que ya reduce el pago desde el registro del trabajador (vacío si no aplica ninguna excepción). */
    String excepcionesIniciales() {
        return new DatosPago(fechaIngreso, fechaCese, sueldoBase, asignacionFamiliar, sistemaPension, afp, tipoComisionAfp, null, null)
                .cambiosHacia(this);
    }

    private String pension() {
        return "AFP".equals(sistemaPension)
                ? "AFP " + Objects.toString(afp, "") + " (" + Objects.toString(tipoComisionAfp, "") + ")"
                : Objects.toString(sistemaPension, "ONP");
    }

    private static String monto(BigDecimal valor) {
        return valor == null ? "-" : valor.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    static String fecha(java.time.LocalDate valor) {
        return valor == null ? "sin fecha" : valor.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    private static String siNo(Boolean valor) {
        return Boolean.TRUE.equals(valor) ? "sí" : "no";
    }

    private static String texto(String codigo) {
        return codigo == null ? "no" : TEXTOS.getOrDefault(codigo, codigo);
    }
}
