package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Component;

/**
 * Pago de horas extra (DS 007-2002-TR, art. 10).
 *
 * Valor hora = remuneración mensual / 30 / jornada diaria.
 * En cada día, las primeras horas extra (por defecto 2) llevan la sobretasa del
 * primer tramo (25 %) y las siguientes la del segundo tramo (35 %).
 * Se paga la hora completa más la sobretasa: 1 h al 25 % = 1.25 × valor hora.
 *
 * No accede a la base de datos.
 */
@Component
public class CalculadoraHorasExtra {

    public static final String HORAS_EXTRA = "HORAS_EXTRA";
    public static final String TRABAJO_DESCANSO = "TRABAJO_DESCANSO";

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final BigDecimal DIAS_MES = new BigDecimal("30");

    public record Parametros(
            BigDecimal sobretasaPrimerTramo,
            BigDecimal sobretasaSegundoTramo,
            BigDecimal horasPrimerTramo,
            BigDecimal jornadaDiariaHoras
    ) {
    }

    /**
     * @param horasTramo1 horas pagadas con la sobretasa del primer tramo
     * @param horasTramo2 horas pagadas con la sobretasa del segundo tramo
     */
    public record Resultado(BigDecimal horasTramo1, BigDecimal horasTramo2, BigDecimal valorHora, BigDecimal monto) {

        public BigDecimal totalHoras() {
            return horasTramo1.add(horasTramo2);
        }
    }

    /**
     * @param remuneracionMensual sueldo básico + asignación familiar
     * @param horasExtraPorDia    horas extra de cada día trabajado en el periodo
     */
    public Resultado calcular(BigDecimal remuneracionMensual, List<BigDecimal> horasExtraPorDia, Parametros parametros) {
        BigDecimal tramo1 = BigDecimal.ZERO;
        BigDecimal tramo2 = BigDecimal.ZERO;

        // Los tramos se cuentan por día: 3 h un lunes = 2 h al 25 % + 1 h al 35 %.
        for (BigDecimal horas : horasExtraPorDia) {
            if (horas == null || horas.signum() <= 0) {
                continue;
            }
            BigDecimal primeras = horas.min(parametros.horasPrimerTramo());
            tramo1 = tramo1.add(primeras);
            tramo2 = tramo2.add(horas.subtract(primeras));
        }

        BigDecimal valorHora = remuneracionMensual
                .divide(DIAS_MES.multiply(parametros.jornadaDiariaHoras()), 10, RoundingMode.HALF_UP);

        BigDecimal monto = tramo1.multiply(factor(parametros.sobretasaPrimerTramo()))
                .add(tramo2.multiply(factor(parametros.sobretasaSegundoTramo())))
                .multiply(valorHora)
                .setScale(2, RoundingMode.HALF_UP);

        return new Resultado(tramo1, tramo2, valorHora.setScale(4, RoundingMode.HALF_UP), monto);
    }

    /**
     * Trabajo en el día de descanso semanal sin descanso sustitutorio (D.Leg. 713, art. 3):
     * cada hora se paga con el valor hora más la sobretasa (100 % = 2 × valor hora).
     * No es sobretiempo: no se reparte en tramos de 25 % / 35 %.
     */
    public BigDecimal calcularDescanso(BigDecimal remuneracionMensual, BigDecimal horas,
                                       BigDecimal sobretasa, Parametros parametros) {
        if (horas == null || horas.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal valorHora = remuneracionMensual
                .divide(DIAS_MES.multiply(parametros.jornadaDiariaHoras()), 10, RoundingMode.HALF_UP);
        return horas.multiply(valorHora).multiply(factor(sobretasa)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal factor(BigDecimal sobretasa) {
        return BigDecimal.ONE.add(sobretasa.divide(CIEN, 6, RoundingMode.HALF_UP));
    }
}
