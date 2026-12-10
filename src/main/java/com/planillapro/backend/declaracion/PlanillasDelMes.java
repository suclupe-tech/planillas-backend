package com.planillapro.backend.declaracion;

import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;

/**
 * Qué planillas se declaran en un mes. Las declaraciones mensuales (PLAME, AFPnet) incluyen todo
 * lo pagado en el mes: la planilla mensual, la gratificación (julio y diciembre), el depósito
 * de CTS (mayo y noviembre) y las liquidaciones de los ceses del mes.
 */
@Component
public class PlanillasDelMes {

    private final PeriodoPlanillaRepository periodoPlanillaRepository;

    public PlanillasDelMes(PeriodoPlanillaRepository periodoPlanillaRepository) {
        this.periodoPlanillaRepository = periodoPlanillaRepository;
    }

    /** Planillas de la empresa pagadas en el mes, de la más antigua a la más reciente. */
    public List<PeriodoPlanilla> pagadasEn(Long empresaId, YearMonth mes) {
        return periodoPlanillaRepository.findByEmpresaId(empresaId).stream()
                .filter(p -> mes.equals(mesDePago(p)))
                .sorted(Comparator.comparing(PeriodoPlanilla::getFechaFin))
                .toList();
    }

    /** Aviso por cada planilla todavía abierta (se debe cerrar antes de declarar). */
    public static List<String> abiertas(List<PeriodoPlanilla> periodos) {
        return periodos.stream()
                .filter(p -> !"CERRADO".equalsIgnoreCase(p.getEstado()))
                .map(p -> "\"" + p.getNombre() + "\" está abierta: ciérrala antes de declarar.")
                .toList();
    }

    /** Mes en que se paga (y se declara) cada planilla. */
    public static YearMonth mesDePago(PeriodoPlanilla p) {
        YearMonth fin = YearMonth.from(p.getFechaFin());
        return switch (p.getTipo().toUpperCase()) {
            case "MENSUAL", "LIQUIDACION" -> fin;
            case "GRATIFICACION" -> fin.getMonthValue() == 6 ? fin.plusMonths(1) : fin; // julio y diciembre
            case "CTS" -> fin.plusMonths(1);                                              // mayo y noviembre
            default -> null;
        };
    }
}
