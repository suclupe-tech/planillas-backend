package com.planillapro.backend;

import java.time.ZoneId;
import java.util.TimeZone;

/**
 * La aplicación trabaja en hora de Perú, sin importar la zona del servidor (Render corre en UTC).
 * Sin esto, desde las 19:00 de Lima la auditoría, las boletas, los reportes y el "hoy" de vacaciones
 * marcaban el día siguiente y 5 horas de más. Perú no tiene horario de verano.
 */
public final class ZonaHoraria {

    public static final ZoneId PERU = ZoneId.of("America/Lima");

    private ZonaHoraria() {
    }

    /** Fija la zona por defecto de la JVM: LocalDate.now() y LocalDateTime.now() quedan en hora de Perú. */
    public static void fijar() {
        TimeZone.setDefault(TimeZone.getTimeZone(PERU));
    }
}
