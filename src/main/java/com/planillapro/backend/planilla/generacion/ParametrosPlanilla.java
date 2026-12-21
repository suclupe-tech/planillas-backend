package com.planillapro.backend.planilla.generacion;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import com.planillapro.backend.parametro.ParametroLegalService;
import com.planillapro.backend.planilla.calculo.CalculadoraHorasExtra;
import com.planillapro.backend.planilla.calculo.ParametrosCalculo;
import com.planillapro.backend.trabajador.Trabajador;

/** Valores legales vigentes en una fecha, agrupados como los piden las calculadoras. */
@Component
public class ParametrosPlanilla {

    private final ParametroLegalService parametroLegalService;

    public ParametrosPlanilla(ParametroLegalService parametroLegalService) {
        this.parametroLegalService = parametroLegalService;
    }

    public BigDecimal valor(String codigo, LocalDate fecha) {
        return parametroLegalService.obtenerValor(codigo, fecha);
    }

    /** RMV, asignación familiar, ONP, EsSalud y AFP (con la comisión de la AFP del trabajador). */
    public ParametrosCalculo calculo(Trabajador trabajador, LocalDate fecha) {
        BigDecimal comisionAfp = BigDecimal.ZERO;

        if ("AFP".equals(trabajador.getSistemaPension())) {
            String codigoComision = "MIXTA".equals(trabajador.getTipoComisionAfp())
                    ? ParametroLegalService.AFP_COMISION_MIXTA_FLUJO
                    : ParametroLegalService.AFP_COMISION_FLUJO_PREFIJO + trabajador.getAfp();

            comisionAfp = valor(codigoComision, fecha);
        }

        return new ParametrosCalculo(
                valor(ParametroLegalService.RMV, fecha),
                valor(ParametroLegalService.ASIGNACION_FAMILIAR_PORCENTAJE, fecha),
                valor(ParametroLegalService.ONP_TASA, fecha),
                valor(ParametroLegalService.ESSALUD_TASA, fecha),
                valor(ParametroLegalService.AFP_APORTE_OBLIGATORIO, fecha),
                valor(ParametroLegalService.AFP_PRIMA_SEGURO, fecha),
                valor(ParametroLegalService.AFP_REMUNERACION_MAXIMA_ASEGURABLE, fecha),
                comisionAfp
        );
    }

    public CalculadoraHorasExtra.Parametros horasExtra(LocalDate fecha) {
        return new CalculadoraHorasExtra.Parametros(
                valor(ParametroLegalService.HORAS_EXTRA_SOBRETASA_PRIMER_TRAMO, fecha),
                valor(ParametroLegalService.HORAS_EXTRA_SOBRETASA_SEGUNDO_TRAMO, fecha),
                valor(ParametroLegalService.HORAS_EXTRA_HORAS_PRIMER_TRAMO, fecha),
                valor(ParametroLegalService.JORNADA_DIARIA_HORAS, fecha)
        );
    }

    /** Sobretasa por trabajar el día de descanso sin descanso sustitutorio (D.Leg. 713, art. 3). */
    public BigDecimal sobretasaDescanso(LocalDate fecha) {
        return valor(ParametroLegalService.DESCANSO_SOBRETASA, fecha);
    }
}
