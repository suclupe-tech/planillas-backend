package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Promedio de remuneraciones variables (horas extra, comisiones, bonificaciones).
 *
 * Cada concepto se evalúa por separado: es regular si se pagó en 3 o más meses de los 6
 * del periodo de referencia, y entonces entra la suma ÷ 6 (DL 650 art. 19, DS 005-2002-TR
 * art. 3, DS 012-92-TR art. 16). Si se pagó en menos de 3 meses, no entra.
 */
public final class RemuneracionVariable {

    public static final int MESES_MINIMOS = 3;
    private static final BigDecimal SEIS = new BigDecimal("6");

    /** @param porConcepto promedio de cada concepto regular (nombre → monto) */
    public record Promedio(BigDecimal total, Map<String, BigDecimal> porConcepto) {

        public static final Promedio CERO = new Promedio(BigDecimal.ZERO, Map.of());

        /** "Horas extra 30.00, Comisiones 250.00" */
        public String detalle() {
            return porConcepto.entrySet().stream()
                    .map(e -> e.getKey() + " " + String.format(Locale.US, "%,.2f", e.getValue()))
                    .collect(Collectors.joining(", "));
        }
    }

    private RemuneracionVariable() {
    }

    /** @param montosPorMes concepto → monto pagado en cada planilla mensual del periodo de referencia */
    public static Promedio promedio(Map<String, List<BigDecimal>> montosPorMes) {
        if (montosPorMes == null || montosPorMes.isEmpty()) {
            return Promedio.CERO;
        }
        Map<String, BigDecimal> porConcepto = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, List<BigDecimal>> e : montosPorMes.entrySet()) {
            List<BigDecimal> pagados = e.getValue().stream().filter(m -> m != null && m.signum() > 0).toList();
            if (pagados.size() < MESES_MINIMOS) {
                continue;
            }
            BigDecimal promedio = pagados.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(SEIS, 2, RoundingMode.HALF_UP);
            porConcepto.put(e.getKey(), promedio);
            total = total.add(promedio);
        }
        return new Promedio(total, porConcepto);
    }
}
