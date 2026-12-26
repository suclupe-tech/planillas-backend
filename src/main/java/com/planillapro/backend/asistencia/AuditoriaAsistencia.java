package com.planillapro.backend.asistencia;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/**
 * Deja en la auditoría todo lo que cambia horas pagables: asistencias registradas a mano o importadas,
 * horario y feriados. Cada registro dice qué cambió (antes → después) para poder responder después
 * "¿quién cambió esto y cuándo?". Se guarda en la misma transacción que el cambio.
 */
@Component
public class AuditoriaAsistencia {

    private static final int LARGO_MAXIMO = 500;
    private static final DateTimeFormatter DDMMYYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final AuditoriaPlanillaService auditoria;
    private final EmpresaRepository empresaRepository;
    private final TrabajadorRepository trabajadorRepository;

    public AuditoriaAsistencia(AuditoriaPlanillaService auditoria, EmpresaRepository empresaRepository,
                               TrabajadorRepository trabajadorRepository) {
        this.auditoria = auditoria;
        this.empresaRepository = empresaRepository;
        this.trabajadorRepository = trabajadorRepository;
    }

    /** Foto de una asistencia para comparar antes y después de editarla. */
    public record Foto(Long trabajadorId, LocalDate fecha, LocalTime entrada, LocalTime salida, String estado,
                       BigDecimal horasExtra, BigDecimal horasDescanso, LocalDate diaLibre) {

        public static Foto de(Asistencia a) {
            return new Foto(a.getTrabajadorId(), a.getFecha(), a.getHoraEntrada(), a.getHoraSalida(), a.getEstado(),
                    a.getHorasExtra(), a.getHorasDescanso(), a.getFechaDescansoSustitutorio());
        }
    }

    public void creada(Asistencia a) {
        registrar(a.getEmpresaId(), a.getTrabajadorId(), "CREAR_ASISTENCIA", resumen(Foto.de(a)));
    }

    public void eliminada(Foto antes, Long empresaId) {
        registrar(empresaId, antes.trabajadorId(), "ELIMINAR_ASISTENCIA", resumen(antes));
    }

    /** No registra nada si la edición no cambió ningún dato. */
    public void editada(Foto antes, Asistencia a) {
        Foto despues = Foto.de(a);
        List<String> cambios = new ArrayList<>();
        if (!Objects.equals(antes.trabajadorId(), despues.trabajadorId())) {
            cambios.add("trabajador " + nombre(antes.trabajadorId()) + " → " + nombre(despues.trabajadorId()));
        }
        cambio(cambios, "fecha", fecha(antes.fecha()), fecha(despues.fecha()));
        cambio(cambios, "entrada", hora(antes.entrada()), hora(despues.entrada()));
        cambio(cambios, "salida", hora(antes.salida()), hora(despues.salida()));
        cambio(cambios, "estado", texto(antes.estado()), texto(despues.estado()));
        cambio(cambios, "horas extra", horas(antes.horasExtra()), horas(despues.horasExtra()));
        cambio(cambios, "horas en descanso o feriado", horas(antes.horasDescanso()), horas(despues.horasDescanso()));
        cambio(cambios, "día libre a cambio", fecha(antes.diaLibre()), fecha(despues.diaLibre()));
        if (cambios.isEmpty()) {
            return;
        }
        registrar(a.getEmpresaId(), a.getTrabajadorId(), "EDITAR_ASISTENCIA",
                fecha(antes.fecha()) + ": " + String.join("; ", cambios));
    }

    /** Un registro por importación, con el resumen (no uno por fila). */
    public void importada(Long empresaId, int guardadas, int unaMarca, int yaRegistradas, int sinTrabajador,
                          int errores, BigDecimal horasExtra, BigDecimal horasDescanso) {
        registrar(empresaId, null, "IMPORTAR_ASISTENCIA",
                "Zlink: " + guardadas + " asistencias guardadas"
                        + (unaMarca > 0 ? " (" + unaMarca + " con una sola marcación)" : "")
                        + "; " + yaRegistradas + " ya registradas, " + sinTrabajador + " sin trabajador, "
                        + errores + " con error · " + horas(horasExtra) + " h extra, "
                        + horas(horasDescanso) + " h en descanso o feriado");
    }

    /** Cambios de horario y feriados: no son de un trabajador sino de la empresa. */
    public void deEmpresa(Long empresaId, String accion, String descripcion) {
        registrar(empresaId, null, accion, descripcion);
    }

    public static String fecha(LocalDate f) {
        return f == null ? "—" : f.format(DDMMYYYY);
    }

    public static String recalculadas(int n) {
        return n == 0 ? "ninguna asistencia cambió"
                : n == 1 ? "1 asistencia recalculada" : n + " asistencias recalculadas";
    }

    private void registrar(Long empresaId, Long trabajadorId, String accion, String descripcion) {
        Trabajador t = trabajadorId == null ? null : trabajadorRepository.findById(trabajadorId).orElse(null);
        String d = descripcion.length() > LARGO_MAXIMO ? descripcion.substring(0, LARGO_MAXIMO - 1) + "…" : descripcion;
        auditoria.registrar(empresaRepository.getReferenceById(empresaId), null, t, null, accion, d);
    }

    private static String resumen(Foto a) {
        StringBuilder s = new StringBuilder(fecha(a.fecha())).append(": ").append(texto(a.estado()));
        if (a.entrada() != null) {
            s.append(", ").append(hora(a.entrada())).append("–").append(hora(a.salida()));
        }
        if (a.horasExtra() != null && a.horasExtra().signum() > 0) {
            s.append(" · ").append(horas(a.horasExtra())).append(" h extra");
        }
        if (a.horasDescanso() != null && a.horasDescanso().signum() > 0) {
            s.append(" · ").append(horas(a.horasDescanso())).append(" h en descanso o feriado");
        }
        if (a.diaLibre() != null) {
            s.append(" · día libre a cambio el ").append(fecha(a.diaLibre()));
        }
        return s.toString();
    }

    private String nombre(Long trabajadorId) {
        return trabajadorId == null ? "—" : trabajadorRepository.findById(trabajadorId)
                .map(t -> t.getNombres() + " " + t.getApellidos()).orElse("#" + trabajadorId);
    }

    private static void cambio(List<String> cambios, String campo, String antes, String despues) {
        if (!antes.equals(despues)) {
            cambios.add(campo + " " + antes + " → " + despues);
        }
    }

    private static String hora(LocalTime h) {
        return h == null ? "—" : h.format(HHMM);
    }

    private static String horas(BigDecimal h) {
        return h == null ? "0" : h.stripTrailingZeros().toPlainString();
    }

    private static String texto(String estado) {
        if (estado == null) {
            return "—";
        }
        return switch (estado) {
            case "ASISTIO" -> "asistió";
            case "TARDANZA" -> "tardanza";
            case "FALTA" -> "falta";
            default -> estado.toLowerCase().replace('_', ' ');
        };
    }
}
