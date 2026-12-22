package com.planillapro.backend.vacacion.dto;

import java.time.LocalDate;

/**
 * @param limiteNormal  último día del plazo normal de ese año de servicio
 * @param limiteExtendido último día con la acumulación
 * @param estado        VIGENTE (ya hay un descanso de 7 días seguidos de ese año dentro del plazo normal),
 *                      PENDIENTE (falta registrarlo y aún hay tiempo) o SIN_EFECTO (venció sin cumplirse)
 */
public record AcumulacionResponseDTO(
        Long id,
        Integer anioServicio,
        LocalDate fechaAcuerdo,
        String observacion,
        LocalDate limiteNormal,
        LocalDate limiteExtendido,
        String estado
) {
}
