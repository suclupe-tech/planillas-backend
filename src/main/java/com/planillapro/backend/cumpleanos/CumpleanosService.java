package com.planillapro.backend.cumpleanos;

import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
public class CumpleanosService {

    /** La empresa trabaja en hora de Perú; el servidor puede estar en UTC. */
    public static final ZoneId ZONA_PERU = ZoneId.of("America/Lima");

    public static final int DIAS_MAXIMOS = 31;

    private final TrabajadorRepository trabajadores;

    public CumpleanosService(TrabajadorRepository trabajadores) {
        this.trabajadores = trabajadores;
    }

    public List<CumpleanosDTO> proximos(Long empresaId, int dias) {
        return proximos(empresaId, LocalDate.now(ZONA_PERU), dias);
    }

    /** Cumpleaños de trabajadores activos entre hoy y hoy + dias, del más cercano al más lejano. */
    public List<CumpleanosDTO> proximos(Long empresaId, LocalDate hoy, int dias) {
        int rango = Math.max(0, Math.min(dias, DIAS_MAXIMOS));
        return trabajadores.findByEmpresaIdAndEstado(empresaId, "ACTIVO").stream()
                .filter(t -> t.getFechaNacimiento() != null)
                .map(t -> aCumpleanos(t, hoy))
                .filter(c -> c.diasFaltantes() <= rango)
                .sorted(Comparator.comparingInt(CumpleanosDTO::diasFaltantes)
                        .thenComparing(CumpleanosDTO::apellidos, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private CumpleanosDTO aCumpleanos(Trabajador t, LocalDate hoy) {
        LocalDate nacimiento = t.getFechaNacimiento();
        LocalDate fecha = cumpleanosEn(nacimiento, hoy.getYear());
        if (fecha.isBefore(hoy)) {
            fecha = cumpleanosEn(nacimiento, hoy.getYear() + 1);
        }
        return new CumpleanosDTO(
                t.getId(),
                t.getNombres(),
                t.getApellidos(),
                Objects.requireNonNullElse(t.getArea(), ""),
                Objects.requireNonNullElse(t.getCargo(), ""),
                fecha,
                (int) ChronoUnit.DAYS.between(hoy, fecha),
                fecha.getYear() - nacimiento.getYear());
    }

    /** Quien nació un 29 de febrero celebra el 28 en los años no bisiestos. */
    static LocalDate cumpleanosEn(LocalDate nacimiento, int anio) {
        MonthDay dia = MonthDay.from(nacimiento);
        if (!dia.isValidYear(anio)) {
            return LocalDate.of(anio, 2, 28);
        }
        return dia.atYear(anio);
    }

}
