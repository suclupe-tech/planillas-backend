package com.planillapro.backend.afpnet;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.trabajador.Trabajador;

class DeclaracionAfpTest {

    private static final YearMonth MARZO = YearMonth.of(2027, 3);

    private Trabajador trabajador(long id, String pension, LocalDate ingreso, LocalDate cese) {
        Trabajador t = new Trabajador();
        t.setId(id);
        t.setNombres("Ana");
        t.setApellidos("Perez " + id);
        t.setSistemaPension(pension);
        t.setFechaIngreso(ingreso);
        t.setFechaCese(cese);
        return t;
    }

    private DetallePlanilla linea(Trabajador t, String codigo, String tipo, boolean afectaAfp, String monto) {
        ConceptoPlanilla c = new ConceptoPlanilla();
        c.setCodigo(codigo);
        c.setAfectaAfpOnp(afectaAfp);
        DetallePlanilla d = new DetallePlanilla();
        d.setTrabajador(t);
        d.setConceptoPlanilla(c);
        d.setTipo(tipo);
        d.setMonto(new BigDecimal(monto));
        return d;
    }

    @Test
    void sumaIngresosAfectosYAportesDeTodasLasPlanillasDelMes() {
        Trabajador ana = trabajador(1, "AFP", LocalDate.of(2027, 3, 10), null);
        List<DeclaracionAfp.Afiliado> afiliados = DeclaracionAfp.calcular(List.of(
                linea(ana, "SUELDO_BASICO", "INGRESO", true, "2000"),
                linea(ana, "HORAS_EXTRA", "INGRESO", true, "150.50"),
                linea(ana, "GRATIFICACION", "INGRESO", false, "2000"),
                linea(ana, "AFP_APORTE_OBLIGATORIO", "DESCUENTO", false, "215.05"),
                linea(ana, "AFP_PRIMA_SEGURO", "DESCUENTO", false, "29.67"),
                linea(ana, "AFP_COMISION", "DESCUENTO", false, "33.33")), MARZO);

        assertThat(afiliados).hasSize(1);
        DeclaracionAfp.Afiliado a = afiliados.get(0);
        assertThat(a.remuneracionAsegurable()).isEqualByComparingTo("2150.50");
        assertThat(a.total()).isEqualByComparingTo("278.05");
        assertThat(a.inicioRelacionLaboral()).isTrue();
        assertThat(a.ceseRelacionLaboral()).isFalse();
    }

    @Test
    void ignoraOnpYMarcaElCese() {
        Trabajador onp = trabajador(1, "ONP", LocalDate.of(2020, 1, 1), null);
        Trabajador cesado = trabajador(2, "AFP", LocalDate.of(2020, 1, 1), LocalDate.of(2027, 3, 15));
        List<DeclaracionAfp.Afiliado> afiliados = DeclaracionAfp.calcular(List.of(
                linea(onp, "SUELDO_BASICO", "INGRESO", true, "1500"),
                linea(cesado, "VACACIONES_TRUNCAS", "INGRESO", true, "800")), MARZO);

        assertThat(afiliados).extracting(a -> a.trabajador().getId()).containsExactly(2L);
        assertThat(afiliados.get(0).ceseRelacionLaboral()).isTrue();
        assertThat(afiliados.get(0).inicioRelacionLaboral()).isFalse();
    }
}
