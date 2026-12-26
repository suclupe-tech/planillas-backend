package com.planillapro.backend.horario.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Horario semanal completo (7 días).
 *
 * <p>Al guardar se envían {@code dias} y, opcionalmente, {@code vigenteDesde}: desde qué fecha rige el cambio.
 * Sin fecha rige desde hoy, salvo el primer horario de la empresa, que rige desde lo más antiguo posible.
 *
 * <p>En la respuesta, {@code dias} es el horario que rige hoy, {@code vigenteDesde} desde cuándo rige
 * (null = desde el inicio), {@code vigenciaMinima} la fecha más antigua desde la que puede regir un cambio
 * (el día siguiente a la última planilla cerrada; null = sin límite), {@code versiones} el historial y
 * {@code hoy} la fecha de hoy en Perú, para que la pantalla no dependa de la zona horaria del navegador.
 */
public record HorarioEmpresaDTO(
        @NotNull @Size(min = 7, max = 7, message = "El horario debe tener los 7 días de la semana")
        List<@Valid DiaHorarioDTO> dias,
        BigDecimal horasSemanales,
        Boolean personalizado,
        String advertencia,
        /** Al guardar: días libres a cambio que cayeron en un día que ahora es de descanso y se quitaron. */
        List<String> descansosQuitados,
        LocalDate vigenteDesde,
        LocalDate vigenciaMinima,
        List<VersionHorarioDTO> versiones,
        /** Al guardar: asistencias cuyas horas cambiaron con el nuevo horario. */
        Integer asistenciasRecalculadas,
        LocalDate hoy
) {
    public HorarioEmpresaDTO(List<DiaHorarioDTO> dias, BigDecimal horasSemanales, Boolean personalizado, String advertencia) {
        this(dias, horasSemanales, personalizado, advertencia, List.of(), null, null, List.of(), null, null);
    }

    /** Pedido de guardado: estos días, rigiendo desde {@code desde}. */
    public static HorarioEmpresaDTO pedido(List<DiaHorarioDTO> dias, LocalDate desde) {
        return new HorarioEmpresaDTO(dias, null, null, null, List.of(), desde, null, List.of(), null, null);
    }

    public HorarioEmpresaDTO conResultado(List<String> quitados, int recalculadas) {
        return new HorarioEmpresaDTO(dias, horasSemanales, personalizado, advertencia, quitados,
                vigenteDesde, vigenciaMinima, versiones, recalculadas, hoy);
    }
}
