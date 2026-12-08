package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import com.planillapro.backend.vacacion.SaldoVacaciones;

/**
 * Indemnización vacacional (DL 713, art. 23): por cada año cuyas vacaciones no se gozaron
 * dentro del plazo, una remuneración (sueldo + asignación familiar) proporcional a los días
 * no gozados: rem. ÷ 30 × días. No es remunerativa: no paga AFP/ONP ni EsSalud.
 *
 * Fuera de alcance: gerentes y trabajadores de dirección que decidieron no gozarlas
 * (no les corresponde) y remuneraciones variables.
 */
public final class IndemnizacionVacacional {

    public static final String CODIGO = "INDEMNIZACION_VACACIONAL";

    private static final BigDecimal TREINTA = new BigDecimal("30");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private IndemnizacionVacacional() {
    }

    /** Una sola línea con todos los vencimientos (null si no hay). */
    public static LineaCalculo linea(List<SaldoVacaciones.Vencimiento> vencimientos, BigDecimal remuneracion) {
        int dias = vencimientos.stream().mapToInt(SaldoVacaciones.Vencimiento::dias).sum();
        if (dias == 0) {
            return null;
        }
        BigDecimal monto = remuneracion.multiply(BigDecimal.valueOf(dias)).divide(TREINTA, 2, RoundingMode.HALF_UP);
        String detalle = vencimientos.stream()
                .map(v -> v.dias() + (v.dias() == 1 ? " día" : " días") + " del año " + v.anio()
                        + " de servicio · venció el " + v.fechaVencimiento().format(FECHA))
                .collect(Collectors.joining("\n"));
        return new LineaCalculo(CODIGO, monto,
                detalle + "\nrem. " + String.format(Locale.US, "%,.2f", remuneracion) + " ÷ 30 × " + dias);
    }
}
