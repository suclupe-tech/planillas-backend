package com.planillapro.backend.horario;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.Asistencia;
import com.planillapro.backend.asistencia.AsistenciaRepository;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/**
 * Si la empresa cambia su horario y el día libre a cambio de un domingo trabajado pasa a ser día de
 * descanso, ya no compensa nada: se quita y se avisa. Lo anterior a la vigencia del cambio no se toca.
 */
@SpringBootTest
@Transactional
class CambioHorarioIntegracionTest {

    private static final LocalDate DOMINGO = LocalDate.of(2026, 11, 15);
    private static final LocalDate MIERCOLES = LocalDate.of(2026, 11, 11);

    @MockitoBean private AuthenticatedUserService authenticatedUserService;
    /** La auditoría de estos cambios se prueba aparte, con un usuario real (AuditoriaAsistenciaIntegracionTest). */
    @MockitoBean private com.planillapro.backend.asistencia.AuditoriaAsistencia auditoriaAsistencia;
    @Autowired private CambioHorarioService cambioHorario;
    @Autowired private EmpresaRepository empresas;
    @Autowired private TrabajadorRepository trabajadores;
    @Autowired private AsistenciaRepository asistencias;

    private Empresa empresa;
    private Asistencia domingo;

    @BeforeEach
    void datos() {
        empresa = new Empresa();
        empresa.setRuc("20999000677");
        empresa.setRazonSocial("CAMBIO HORARIO SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa = empresas.save(empresa);

        Trabajador t = new Trabajador();
        t.setEmpresa(empresa);
        t.setTipoDocumento("DNI");
        t.setNumeroDocumento("70000077");
        t.setNombres("Raúl");
        t.setApellidos("Ficticio Horario");
        t.setSueldoBase(new BigDecimal("2400"));
        t.setFechaIngreso(LocalDate.of(2024, 1, 1));
        t = trabajadores.save(t);

        // Trabajó el domingo 15 (descanso) y se le dio libre el miércoles 11, en la misma semana.
        domingo = new Asistencia();
        domingo.setEmpresaId(empresa.getId());
        domingo.setTrabajadorId(t.getId());
        domingo.setFecha(DOMINGO);
        domingo.setHoraEntrada(java.time.LocalTime.of(8, 0));
        domingo.setHoraSalida(java.time.LocalTime.of(13, 0));
        domingo.setHorasTrabajadas(new BigDecimal("5"));
        domingo.setHorasExtra(BigDecimal.ZERO);
        domingo.setHorasDescanso(new BigDecimal("5"));
        domingo.setEstado("ASISTIO");
        domingo.setFechaDescansoSustitutorio(MIERCOLES);
        domingo = asistencias.saveAndFlush(domingo);
    }

    /** Lunes a sábado 8 h y domingo descanso, salvo los días indicados, que pasan a descanso. */
    private static HorarioEmpresaDTO horarioConDescanso(LocalDate desde, int... diasDeDescanso) {
        List<DiaHorarioDTO> dias = new ArrayList<>();
        for (int d = 1; d <= 7; d++) {
            boolean descanso = d == 7;
            for (int x : diasDeDescanso) {
                descanso |= x == d;
            }
            dias.add(new DiaHorarioDTO(d, descanso ? BigDecimal.ZERO : new BigDecimal("8"), descanso ? 0 : 60));
        }
        return HorarioEmpresaDTO.pedido(dias, desde);
    }

    private LocalDate diaLibre() {
        return asistencias.findById(domingo.getId()).orElseThrow().getFechaDescansoSustitutorio();
    }

    @Test
    void siElDiaLibrePasaASerDescansoSeQuitaYSeAvisa() {
        HorarioEmpresaDTO r = cambioHorario.guardar(empresa.getId(), horarioConDescanso(LocalDate.of(2026, 11, 10), 3), LocalDate.of(2026, 11, 10));

        assertThat(diaLibre()).isNull();
        assertThat(r.descansosQuitados()).singleElement().asString()
                .contains("Raúl Ficticio Horario").contains("11/11/2026").contains("15/11/2026").contains("100 %");
    }

    @Test
    void siElDiaLibreSigueSiendoLaborableNoCambiaNada() {
        HorarioEmpresaDTO r = cambioHorario.guardar(empresa.getId(), horarioConDescanso(LocalDate.of(2026, 11, 10), 6), LocalDate.of(2026, 11, 10));

        assertThat(diaLibre()).isEqualTo(MIERCOLES);
        assertThat(r.descansosQuitados()).isEmpty();
    }

    @Test
    void unDiaLibreQueYaPasoNoSeReescribe() {
        // El cambio rige desde el 12: el miércoles 11 se rige por el horario de entonces.
        HorarioEmpresaDTO r = cambioHorario.guardar(empresa.getId(), horarioConDescanso(LocalDate.of(2026, 11, 12), 3), LocalDate.of(2026, 11, 12));

        assertThat(diaLibre()).isEqualTo(MIERCOLES);
        assertThat(r.descansosQuitados()).isEmpty();
    }
}
