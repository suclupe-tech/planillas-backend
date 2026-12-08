package com.planillapro.backend.planilla.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.planillapro.backend.shared.exception.BusinessException;

/**
 * Calcula los conceptos automáticos de una planilla MENSUAL (régimen general y pequeña empresa).
 *
 * No accede a la base de datos: recibe datos y parámetros y devuelve montos.
 * Así cada regla se puede probar con ejemplos exactos.
 *
 * Fuera de alcance por ahora: microempresa, renta de 5ta categoría,
 * gratificaciones, CTS y vacaciones.
 */
@Component
public class CalculadoraPlanilla {

    public static final String ASIGNACION_FAMILIAR = "ASIGNACION_FAMILIAR";
    public static final String ONP = "ONP";
    public static final String AFP_APORTE_OBLIGATORIO = "AFP_APORTE_OBLIGATORIO";
    public static final String AFP_PRIMA_SEGURO = "AFP_PRIMA_SEGURO";
    public static final String AFP_COMISION = "AFP_COMISION";
    public static final String ESSALUD = "ESSALUD";

    /** Conceptos que maneja la calculadora: se recalculan cada vez que se genera la planilla. */
    public static final Set<String> CONCEPTOS_AUTOMATICOS = Set.of(
            ASIGNACION_FAMILIAR,
            ONP,
            AFP_APORTE_OBLIGATORIO,
            AFP_PRIMA_SEGURO,
            AFP_COMISION,
            ESSALUD
    );

    private static final BigDecimal CIEN = new BigDecimal("100");

    public List<LineaCalculo> calcular(DatosTrabajadorCalculo datos, ParametrosCalculo parametros) {
        if ("MICRO_EMPRESA".equals(datos.regimenLaboral())) {
            throw new BusinessException("El cálculo automático para microempresa aún no está disponible");
        }

        List<LineaCalculo> lineas = new ArrayList<>();

        // Asignación familiar: solo régimen general (en MYPE no es obligatoria; por confirmar).
        BigDecimal asignacionFamiliar = asignacionFamiliar(
                datos.regimenLaboral(), datos.tieneAsignacionFamiliar(), parametros);

        if (asignacionFamiliar.signum() > 0) {
            lineas.add(new LineaCalculo(ASIGNACION_FAMILIAR, asignacionFamiliar));
        }

        // La asignación familiar es remunerativa: paga pensión y EsSalud.
        BigDecimal basePension = datos.ingresosAfectosPension().add(asignacionFamiliar);
        BigDecimal baseEssalud = datos.ingresosAfectosEssalud().add(asignacionFamiliar);

        lineas.addAll(lineasPension(datos.sistemaPension(), basePension, parametros));

        // EsSalud: la base mínima es la RMV.
        BigDecimal baseEssaludFinal = baseEssalud.max(parametros.rmv());
        lineas.add(new LineaCalculo(ESSALUD, porcentaje(baseEssaludFinal, parametros.essaludTasa())));

        return lineas;
    }

    /**
     * Aportes sobre ingresos sueltos (p. ej. vacaciones en una liquidación):
     * AFP/ONP y EsSalud sin base mínima, porque la RMV ya se aplicó en la planilla del mes.
     * Microempresa: sin EsSalud (sus trabajadores van al SIS).
     */
    public List<LineaCalculo> calcularAportesSobre(
            String regimenLaboral,
            String sistemaPension,
            BigDecimal base,
            ParametrosCalculo parametros
    ) {
        List<LineaCalculo> lineas = new ArrayList<>();
        if (base.signum() <= 0) {
            return lineas;
        }
        lineas.addAll(lineasPension(sistemaPension, base, parametros));
        if (!"MICRO_EMPRESA".equals(regimenLaboral)) {
            lineas.add(new LineaCalculo(ESSALUD, porcentaje(base, parametros.essaludTasa())));
        }
        return lineas;
    }

    private List<LineaCalculo> lineasPension(String sistemaPension, BigDecimal basePension, ParametrosCalculo parametros) {
        List<LineaCalculo> lineas = new ArrayList<>();

        if ("AFP".equals(sistemaPension)) {
            lineas.add(new LineaCalculo(
                    AFP_APORTE_OBLIGATORIO,
                    porcentaje(basePension, parametros.afpAporteObligatorio())
            ));

            // La prima de seguro tiene tope: la remuneración máxima asegurable.
            BigDecimal basePrima = basePension.min(parametros.afpRemuneracionMaximaAsegurable());
            lineas.add(new LineaCalculo(
                    AFP_PRIMA_SEGURO,
                    porcentaje(basePrima, parametros.afpPrimaSeguro())
            ));

            BigDecimal comision = porcentaje(basePension, parametros.afpComisionSobreRemuneracion());

            if (comision.signum() > 0) {
                lineas.add(new LineaCalculo(AFP_COMISION, comision));
            }
        } else {
            lineas.add(new LineaCalculo(ONP, porcentaje(basePension, parametros.onpTasa())));
        }

        return lineas;
    }

    /** 10 % de la RMV, solo en régimen general y si tiene hijos. */
    public BigDecimal asignacionFamiliar(String regimenLaboral, boolean tieneHijos, ParametrosCalculo parametros) {
        if ("GENERAL".equals(regimenLaboral) && tieneHijos) {
            return porcentaje(parametros.rmv(), parametros.asignacionFamiliarPorcentaje());
        }
        return BigDecimal.ZERO;
    }

    private BigDecimal porcentaje(BigDecimal base, BigDecimal tasa) {
        return base.multiply(tasa).divide(CIEN, 2, RoundingMode.HALF_UP);
    }
}
