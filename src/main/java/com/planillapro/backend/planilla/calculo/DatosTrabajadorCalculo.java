package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;

/**
 * Lo que la calculadora necesita saber del trabajador en un periodo.
 *
 * @param ingresosAfectosPension suma de ingresos del periodo que pagan AFP/ONP
 *                               (sueldo básico, horas extra, bonificaciones...),
 *                               sin contar la asignación familiar, que calcula la calculadora.
 * @param ingresosAfectosEssalud lo mismo, para EsSalud.
 */
public record DatosTrabajadorCalculo(
        String regimenLaboral,
        String sistemaPension,
        String afp,
        String tipoComisionAfp,
        boolean tieneAsignacionFamiliar,
        BigDecimal ingresosAfectosPension,
        BigDecimal ingresosAfectosEssalud
) {
}
