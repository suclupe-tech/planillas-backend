package com.planillapro.backend.afpnet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.calculo.CalculadoraPlanilla;
import com.planillapro.backend.trabajador.Trabajador;

/**
 * Datos de la declaración mensual a las AFP, sacados de las planillas pagadas en el mes.
 * No conoce el formato del archivo de AFPnet: eso lo resuelve otra clase.
 */
public final class DeclaracionAfp {

    private DeclaracionAfp() {
    }

    /** Lo que se declara de un afiliado. */
    public record Afiliado(
            Trabajador trabajador,
            BigDecimal remuneracionAsegurable,
            boolean inicioRelacionLaboral,
            boolean ceseRelacionLaboral,
            BigDecimal aporteObligatorio,
            BigDecimal primaSeguro,
            BigDecimal comision) {

        public BigDecimal total() {
            return aporteObligatorio.add(primaSeguro).add(comision);
        }
    }

    /**
     * Un afiliado por trabajador en AFP con algo que declarar en el mes.
     * La remuneración asegurable suma los ingresos afectos a AFP (la gratificación no lo está).
     */
    public static List<Afiliado> calcular(List<DetallePlanilla> detallesDelMes, YearMonth mes) {
        Map<Long, Acumulado> porTrabajador = new LinkedHashMap<>();
        for (DetallePlanilla d : detallesDelMes) {
            Trabajador t = d.getTrabajador();
            if (!"AFP".equals(t.getSistemaPension())) {
                continue;
            }
            Acumulado a = porTrabajador.computeIfAbsent(t.getId(), id -> new Acumulado(t));
            ConceptoPlanilla c = d.getConceptoPlanilla();
            BigDecimal monto = d.getMonto() == null ? BigDecimal.ZERO : d.getMonto();
            if ("INGRESO".equals(d.getTipo()) && Boolean.TRUE.equals(c.getAfectaAfpOnp())) {
                a.remuneracion = a.remuneracion.add(monto);
            }
            switch (c.getCodigo()) {
                case CalculadoraPlanilla.AFP_APORTE_OBLIGATORIO -> a.aporte = a.aporte.add(monto);
                case CalculadoraPlanilla.AFP_PRIMA_SEGURO -> a.seguro = a.seguro.add(monto);
                case CalculadoraPlanilla.AFP_COMISION -> a.comision = a.comision.add(monto);
                default -> { }
            }
        }
        return porTrabajador.values().stream()
                .map(a -> new Afiliado(a.trabajador, a.remuneracion,
                        enMes(a.trabajador.getFechaIngreso(), mes), enMes(a.trabajador.getFechaCese(), mes),
                        a.aporte, a.seguro, a.comision))
                .sorted(Comparator.comparing((Afiliado af) -> af.trabajador().getApellidos())
                        .thenComparing(af -> af.trabajador().getNombres())
                        .thenComparing(af -> af.trabajador().getNumeroDocumento()))
                .toList();
    }

    private static boolean enMes(LocalDate fecha, YearMonth mes) {
        return fecha != null && YearMonth.from(fecha).equals(mes);
    }

    private static final class Acumulado {
        private final Trabajador trabajador;
        private BigDecimal remuneracion = BigDecimal.ZERO;
        private BigDecimal aporte = BigDecimal.ZERO;
        private BigDecimal seguro = BigDecimal.ZERO;
        private BigDecimal comision = BigDecimal.ZERO;

        private Acumulado(Trabajador trabajador) {
            this.trabajador = trabajador;
        }
    }
}
