package com.planillapro.backend.dashboard;

import com.planillapro.backend.dashboard.dto.DashboardPlanillaMensualDTO;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.DetallePlanillaService;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.dto.ResumenPlanillaPeriodoDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** El gráfico del dashboard ubica cada planilla en el mes en que se paga. */
class TotalesMensualesDashboardTest {

    private final PeriodoPlanillaRepository periodos = mock(PeriodoPlanillaRepository.class);
    private final DetallePlanillaService detalles = mock(DetallePlanillaService.class);
    private final AuthenticatedUserService usuario = mock(AuthenticatedUserService.class);
    private final DashboardPlanillaService service =
            new DashboardPlanillaService(periodos, detalles, usuario);

    @Test
    void ubicaCadaPlanillaEnSuMesDePagoYSeparaPorTipo() {
        when(usuario.obtenerEmpresaIdActual()).thenReturn(1L);
        List<PeriodoPlanilla> lista = List.of(
                periodo(1L, TipoPlanilla.MENSUAL, "2026-11-01", "2026-11-30", "1000"),
                periodo(2L, TipoPlanilla.CTS, "2026-05-01", "2026-10-31", "300"),
                periodo(3L, TipoPlanilla.GRATIFICACION, "2026-07-01", "2026-12-31", "500"),
                periodo(4L, TipoPlanilla.MENSUAL, "2026-12-01", "2026-12-31", "1100"),
                periodo(5L, TipoPlanilla.LIQUIDACION, "2026-12-01", "2026-12-20", "200")
        );
        when(periodos.findByEmpresaId(1L)).thenReturn(lista);

        List<DashboardPlanillaMensualDTO> meses = service.obtenerTotalesMensuales();

        assertThat(meses).extracting(DashboardPlanillaMensualDTO::getMes).containsExactly(11, 12);

        DashboardPlanillaMensualDTO noviembre = meses.get(0);
        assertThat(noviembre.getNetoMensual()).isEqualByComparingTo("1000");
        assertThat(noviembre.getNetoCts()).isEqualByComparingTo("300");
        assertThat(noviembre.getTotalNetoPagar()).isEqualByComparingTo("1300");

        DashboardPlanillaMensualDTO diciembre = meses.get(1);
        assertThat(diciembre.getNetoMensual()).isEqualByComparingTo("1100");
        assertThat(diciembre.getNetoGratificacion()).isEqualByComparingTo("500");
        assertThat(diciembre.getNetoOtros()).isEqualByComparingTo("200");
        assertThat(diciembre.getNetoCts()).isEqualByComparingTo("0");
        assertThat(diciembre.getTotalNetoPagar()).isEqualByComparingTo("1800");
    }

    @Test
    void laCtsDeNoviembreQueSeDepositaEnMayoDelAnioSiguienteNoSeMezclaDeAnio() {
        when(usuario.obtenerEmpresaIdActual()).thenReturn(1L);
        List<PeriodoPlanilla> lista = List.of(
                periodo(1L, TipoPlanilla.CTS, "2026-11-01", "2027-04-30", "400")
        );
        when(periodos.findByEmpresaId(1L)).thenReturn(lista);

        DashboardPlanillaMensualDTO mayo = service.obtenerTotalesMensuales().get(0);

        assertThat(mayo.getAnio()).isEqualTo(2027);
        assertThat(mayo.getMes()).isEqualTo(5);
    }

    private PeriodoPlanilla periodo(Long id, String tipo, String inicio, String fin, String neto) {
        PeriodoPlanilla p = new PeriodoPlanilla();
        p.setId(id);
        p.setTipo(tipo);
        p.setFechaInicio(LocalDate.parse(inicio));
        p.setFechaFin(LocalDate.parse(fin));

        ResumenPlanillaPeriodoDTO resumen = new ResumenPlanillaPeriodoDTO();
        resumen.setTotalIngresos(new BigDecimal(neto));
        resumen.setTotalDescuentos(BigDecimal.ZERO);
        resumen.setTotalNetoPagar(new BigDecimal(neto));
        when(detalles.calcularResumenPeriodo(id)).thenReturn(resumen);
        return p;
    }
}
