package com.planillapro.backend.suscripcion;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.planillapro.backend.suscripcion.dto.EstadoSuscripcionDTO;

/**
 * Estado de pago de una empresa cliente, calculado a partir de su fecha "pagado hasta":
 * <ul>
 *   <li>SIN_CONTROL: no tiene fecha (la plataforma, la demo, empresas antiguas).</li>
 *   <li>AL_DIA: faltan más de {@code diasAviso} días para el vencimiento.</li>
 *   <li>POR_VENCER: vence dentro de {@code diasAviso} días (se muestra un aviso).</li>
 *   <li>EN_GRACIA: ya venció, pero durante {@code diasGracia} días sigue con acceso completo.</li>
 *   <li>SOLO_LECTURA: pasada la gracia puede ver y descargar todo, pero no registrar cambios.</li>
 * </ul>
 * Nunca se bloquea el acceso por completo de forma automática: el cliente debe poder consultar
 * sus planillas y boletas pasadas. Suspender la empresa sigue siendo una decisión del operador.
 */
@Component
public class Suscripcion {

    public enum Estado { SIN_CONTROL, AL_DIA, POR_VENCER, EN_GRACIA, SOLO_LECTURA }

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Clock reloj;
    private final int diasAviso;
    private final int diasGracia;
    private final int diasPrueba;

    @Autowired
    public Suscripcion(@Value("${app.suscripcion.dias-aviso:7}") int diasAviso,
                       @Value("${app.suscripcion.dias-gracia:5}") int diasGracia,
                       @Value("${app.suscripcion.dias-prueba:30}") int diasPrueba) {
        this(Clock.system(LIMA), diasAviso, diasGracia, diasPrueba);
    }

    public Suscripcion(Clock reloj, int diasAviso, int diasGracia, int diasPrueba) {
        this.reloj = reloj;
        this.diasAviso = diasAviso;
        this.diasGracia = diasGracia;
        this.diasPrueba = diasPrueba;
    }

    public LocalDate hoy() {
        return LocalDate.now(reloj.withZone(LIMA));
    }

    /** Fecha "pagado hasta" con la que empieza una empresa nueva (periodo de prueba). */
    public LocalDate finDePrueba() {
        return hoy().plusDays(diasPrueba);
    }

    public Estado estado(LocalDate pagadoHasta) {
        if (pagadoHasta == null) {
            return Estado.SIN_CONTROL;
        }
        LocalDate hoy = hoy();
        if (!hoy.isAfter(pagadoHasta)) {
            return ChronoUnit.DAYS.between(hoy, pagadoHasta) < diasAviso ? Estado.POR_VENCER : Estado.AL_DIA;
        }
        return hoy.isAfter(pagadoHasta.plusDays(diasGracia)) ? Estado.SOLO_LECTURA : Estado.EN_GRACIA;
    }

    public boolean soloLectura(LocalDate pagadoHasta) {
        return estado(pagadoHasta) == Estado.SOLO_LECTURA;
    }

    public EstadoSuscripcionDTO resumen(LocalDate pagadoHasta) {
        Estado estado = estado(pagadoHasta);
        if (estado == Estado.SIN_CONTROL) {
            return new EstadoSuscripcionDTO(estado.name(), null, null, null, null);
        }
        long dias = ChronoUnit.DAYS.between(hoy(), pagadoHasta);
        LocalDate soloLecturaDesde = pagadoHasta.plusDays(diasGracia + 1L);
        String vence = pagadoHasta.format(FECHA);
        String mensaje = switch (estado) {
            case POR_VENCER -> "Tu suscripción vence " + (dias == 0 ? "hoy" : "el " + vence + " (en " + dias
                    + (dias == 1 ? " día" : " días") + ")")
                    + ". Coordina el pago para seguir calculando planillas sin interrupciones.";
            case EN_GRACIA -> "Tu suscripción venció el " + vence + ". Desde el " + soloLecturaDesde.format(FECHA)
                    + " la cuenta quedará en solo lectura: podrás ver y descargar todo, pero no registrar cambios.";
            case SOLO_LECTURA -> "Tu suscripción venció el " + vence + ". La cuenta está en solo lectura:"
                    + " puedes ver y descargar tus planillas y boletas, pero no registrar cambios hasta renovar el pago.";
            default -> null;
        };
        return new EstadoSuscripcionDTO(estado.name(), pagadoHasta, dias, soloLecturaDesde, mensaje);
    }
}
