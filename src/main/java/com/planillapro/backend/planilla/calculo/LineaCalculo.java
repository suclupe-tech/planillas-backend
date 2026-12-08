package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;

/**
 * Un concepto calculado: se guarda como un detalle de planilla.
 *
 * @param observacion cómo se calculó, si vale la pena mostrarlo en la boleta
 *                    (p. ej. "15 de 30 días"); null usa el texto por defecto.
 */
public record LineaCalculo(String conceptoCodigo, BigDecimal monto, String observacion) {

    public LineaCalculo(String conceptoCodigo, BigDecimal monto) {
        this(conceptoCodigo, monto, null);
    }
}
