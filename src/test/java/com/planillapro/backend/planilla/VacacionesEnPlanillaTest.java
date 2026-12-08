package com.planillapro.backend.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.vacacion.Vacacion;

class VacacionesEnPlanillaTest {

    private static PeriodoPlanilla enero2027() {
        PeriodoPlanilla p = new PeriodoPlanilla();
        p.setTipo("MENSUAL");
        p.setFechaInicio(LocalDate.of(2027, 1, 1));
        p.setFechaFin(LocalDate.of(2027, 1, 31));
        return p;
    }

    private static Vacacion vacacion(String inicio, String fin) {
        Vacacion v = new Vacacion();
        v.setFechaInicio(LocalDate.parse(inicio));
        v.setFechaFin(LocalDate.parse(fin));
        return v;
    }

    private static Trabajador trabajador(LocalDate cese) {
        Trabajador t = new Trabajador();
        t.setFechaIngreso(LocalDate.of(2020, 1, 1));
        t.setFechaCese(cese);
        return t;
    }

    @Test
    void soloCuentanLosDiasDentroDelMes() {
        // 20/12 – 10/01: en enero son 10 días
        int dias = DetallePlanillaService.diasEnPeriodo(
                List.of(vacacion("2026-12-20", "2027-01-10")), enero2027(), trabajador(null));

        assertThat(dias).isEqualTo(10);
    }

    @Test
    void noCuentanDespuesDelCese() {
        int dias = DetallePlanillaService.diasEnPeriodo(
                List.of(vacacion("2027-01-10", "2027-01-25")), enero2027(), trabajador(LocalDate.of(2027, 1, 15)));

        assertThat(dias).isEqualTo(6);
    }
}
