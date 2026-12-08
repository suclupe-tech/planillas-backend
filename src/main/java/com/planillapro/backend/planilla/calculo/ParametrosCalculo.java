package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;

/**
 * Valores legales vigentes en el periodo. Los porcentajes vienen en puntos (10 = 10 %).
 *
 * @param afpComisionSobreRemuneracion comisión que se descuenta del sueldo para la AFP
 *                                     y el tipo de comisión del trabajador.
 */
public record ParametrosCalculo(
        BigDecimal rmv,
        BigDecimal asignacionFamiliarPorcentaje,
        BigDecimal onpTasa,
        BigDecimal essaludTasa,
        BigDecimal afpAporteObligatorio,
        BigDecimal afpPrimaSeguro,
        BigDecimal afpRemuneracionMaximaAsegurable,
        BigDecimal afpComisionSobreRemuneracion
) {
}
