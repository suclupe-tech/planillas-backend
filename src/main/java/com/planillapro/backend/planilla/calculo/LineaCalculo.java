package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;

/** Un concepto calculado: se guarda como un detalle de planilla. */
public record LineaCalculo(String conceptoCodigo, BigDecimal monto) {
}
