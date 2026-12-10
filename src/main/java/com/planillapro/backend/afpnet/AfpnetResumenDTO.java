package com.planillapro.backend.afpnet;

import java.math.BigDecimal;
import java.util.List;

/** Lo que se va a declarar en AFPnet, con los aportes calculados en planilla para compararlos. */
public record AfpnetResumenDTO(
        String periodo,
        String archivo,
        List<String> planillasIncluidas,
        int afiliados,
        List<PorAfp> porAfp,
        BigDecimal totalAportes,
        List<String> advertencias) {

    public record PorAfp(String afp, int afiliados, BigDecimal remuneracionAsegurable,
                         BigDecimal aporteObligatorio, BigDecimal primaSeguro, BigDecimal comision,
                         BigDecimal total) {
    }
}
