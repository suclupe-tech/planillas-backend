package com.planillapro.backend.planilla.generacion;

import com.planillapro.backend.periodo.PeriodoPlanilla;

/** Calcula y guarda las líneas de un tipo de planilla (mensual, gratificación, CTS...). */
public interface GeneradorPlanilla {

    /** Tipo de periodo que atiende, en mayúsculas. */
    String tipo();

    /** Calcula las líneas de todos los trabajadores del periodo y registra la auditoría. */
    void generar(PeriodoPlanilla periodo);
}
