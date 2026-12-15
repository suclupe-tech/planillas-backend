package com.planillapro.backend.cumpleanos;

import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CumpleanosServiceTest {

    private final TrabajadorRepository repo = mock(TrabajadorRepository.class);
    private final CumpleanosService service = new CumpleanosService(repo);

    private static Trabajador trabajador(long id, String nombres, String area, LocalDate nacimiento) {
        Trabajador t = new Trabajador();
        t.setId(id);
        t.setNombres(nombres);
        t.setApellidos("Prueba " + id);
        t.setArea(area);
        t.setFechaNacimiento(nacimiento);
        return t;
    }

    @Test
    void listaHoyYProximosDiasOrdenadosYDejaFueraLosLejanos() {
        LocalDate hoy = LocalDate.of(2026, 12, 15);
        List<Trabajador> lista = List.of(
                trabajador(1, "Lejano", "Ventas", LocalDate.of(1990, 12, 30)),
                trabajador(2, "Pronto", "Finanzas", LocalDate.of(1995, 12, 18)),
                trabajador(3, "Hoy", "Ventas", LocalDate.of(1990, 12, 15)),
                trabajador(4, "SinFecha", "Ventas", null));
        when(repo.findByEmpresaIdAndEstado(1L, "ACTIVO")).thenReturn(lista);

        List<CumpleanosDTO> r = service.proximos(1L, hoy, 7);

        assertThat(r).extracting(CumpleanosDTO::nombres).containsExactly("Hoy", "Pronto");
        assertThat(r.get(0).diasFaltantes()).isZero();
        assertThat(r.get(0).edad()).isEqualTo(36);
        assertThat(r.get(0).area()).isEqualTo("Ventas");
        assertThat(r.get(1).diasFaltantes()).isEqualTo(3);
    }

    @Test
    void cruzaElCambioDeAnio() {
        LocalDate hoy = LocalDate.of(2026, 12, 29);
        List<Trabajador> lista = List.of(trabajador(1, "Enero", "Logística", LocalDate.of(2000, 1, 2)));
        when(repo.findByEmpresaIdAndEstado(1L, "ACTIVO")).thenReturn(lista);

        CumpleanosDTO c = service.proximos(1L, hoy, 7).get(0);

        assertThat(c.fecha()).isEqualTo(LocalDate.of(2027, 1, 2));
        assertThat(c.diasFaltantes()).isEqualTo(4);
        assertThat(c.edad()).isEqualTo(27);
    }

    @Test
    void nacidoEl29DeFebreroCelebraEl28EnAnioNoBisiesto() {
        LocalDate nacimiento = LocalDate.of(2000, 2, 29);
        assertThat(CumpleanosService.cumpleanosEn(nacimiento, 2027)).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(CumpleanosService.cumpleanosEn(nacimiento, 2028)).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    @Test
    void elRangoNoPasaDe31Dias() {
        LocalDate hoy = LocalDate.of(2026, 1, 1);
        when(repo.findByEmpresaIdAndEstado(1L, "ACTIVO"))
                .thenReturn(List.of(trabajador(1, "Marzo", "Ventas", LocalDate.of(1990, 3, 1))));

        assertThat(service.proximos(1L, hoy, 365)).isEmpty();
    }
}
