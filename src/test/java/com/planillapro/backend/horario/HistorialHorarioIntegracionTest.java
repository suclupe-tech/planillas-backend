package com.planillapro.backend.horario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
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
import com.planillapro.backend.asistencia.AsistenciaService;
import com.planillapro.backend.asistencia.dto.AsistenciaRequestDTO;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import com.planillapro.backend.horario.dto.VersionHorarioDTO;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/**
 * El horario tiene historial: cada fecha se calcula con la versión que regía ese día, y un cambio no
 * puede regir dentro de una planilla cerrada. Contra PostgreSQL real.
 */
@SpringBootTest
@Transactional
class HistorialHorarioIntegracionTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 26);
    /** Martes 10/11 y martes 17/11: de 08:00 a 18:00 con 60 min de refrigerio = 9 h trabajadas. */
    private static final LocalDate MARTES_ANTES = LocalDate.of(2026, 11, 10);
    private static final LocalDate MARTES_DESPUES = LocalDate.of(2026, 11, 17);
    private static final LocalDate CAMBIO = LocalDate.of(2026, 11, 16);

    @MockitoBean private AuthenticatedUserService authenticatedUserService;
    /** La auditoría de estos cambios se prueba aparte, con un usuario real (AuditoriaAsistenciaIntegracionTest). */
    @MockitoBean private com.planillapro.backend.asistencia.AuditoriaAsistencia auditoriaAsistencia;
    @Autowired private CambioHorarioService cambioHorario;
    @Autowired private HorarioEmpresaService horarioService;
    @Autowired private AsistenciaService asistenciaService;
    @Autowired private EmpresaRepository empresas;
    @Autowired private TrabajadorRepository trabajadores;
    @Autowired private AsistenciaRepository asistencias;
    @Autowired private PeriodoPlanillaRepository periodos;

    private Empresa empresa;
    private Trabajador trabajador;

    @BeforeEach
    void datos() {
        empresa = new Empresa();
        empresa.setRuc("20999000688");
        empresa.setRazonSocial("HISTORIAL HORARIO SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa = empresas.save(empresa);

        trabajador = new Trabajador();
        trabajador.setEmpresa(empresa);
        trabajador.setTipoDocumento("DNI");
        trabajador.setNumeroDocumento("70000088");
        trabajador.setNombres("Lucía");
        trabajador.setApellidos("Ficticia Historial");
        trabajador.setSueldoBase(new BigDecimal("2400"));
        trabajador.setFechaIngreso(LocalDate.of(2024, 1, 1));
        trabajador = trabajadores.save(trabajador);
    }

    /** Lunes a sábado con la jornada indicada (60 min de refrigerio) y domingo descanso. */
    private static HorarioEmpresaDTO semana(String jornada, LocalDate desde) {
        List<DiaHorarioDTO> dias = new ArrayList<>();
        for (int d = 1; d <= 7; d++) {
            dias.add(d == 7 ? new DiaHorarioDTO(d, BigDecimal.ZERO, 0) : new DiaHorarioDTO(d, new BigDecimal(jornada), 60));
        }
        return HorarioEmpresaDTO.pedido(dias, desde);
    }

    private Asistencia nueveHoras(LocalDate fecha) {
        Asistencia a = new Asistencia();
        a.setEmpresaId(empresa.getId());
        a.setTrabajadorId(trabajador.getId());
        a.setFecha(fecha);
        a.setHoraEntrada(LocalTime.of(8, 0));
        a.setHoraSalida(LocalTime.of(18, 0));
        a.setEstado("ASISTIO");
        a.setHorasTrabajadas(new BigDecimal("9"));
        a.setHorasExtra(new BigDecimal("1"));
        a.setHorasDescanso(BigDecimal.ZERO);
        return asistencias.saveAndFlush(a);
    }

    private BigDecimal extra(Asistencia a) {
        return asistencias.findById(a.getId()).orElseThrow().getHorasExtra();
    }

    private void cerrarPlanilla(LocalDate inicio, LocalDate fin) {
        PeriodoPlanilla p = new PeriodoPlanilla();
        p.setEmpresa(empresa);
        p.setNombre("Planilla cerrada de prueba");
        p.setTipo("MENSUAL");
        p.setFechaInicio(inicio);
        p.setFechaFin(fin);
        p.setEstado("CERRADO");
        periodos.saveAndFlush(p);
    }

    @Test
    void cadaFechaSeCalculaConElHorarioQueRegiaEseDia() {
        cambioHorario.guardar(empresa.getId(), semana("8", null), HOY);   // primero: desde el inicio
        cambioHorario.guardar(empresa.getId(), semana("9", CAMBIO), HOY);

        assertThat(horarioService.diaDe(empresa.getId(), MARTES_ANTES).horasJornada()).isEqualByComparingTo("8");
        assertThat(horarioService.diaDe(empresa.getId(), MARTES_DESPUES).horasJornada()).isEqualByComparingTo("9");

        // Editar hoy una asistencia antigua la calcula con el horario de su fecha, no con el actual.
        Asistencia antes = nueveHoras(MARTES_ANTES);
        AsistenciaRequestDTO edicion = new AsistenciaRequestDTO();
        edicion.setEmpresaId(empresa.getId());
        edicion.setTrabajadorId(trabajador.getId());
        edicion.setFecha(MARTES_ANTES);
        edicion.setHoraEntrada(LocalTime.of(8, 0));
        edicion.setHoraSalida(LocalTime.of(18, 0));
        edicion.setEstado("ASISTIO");
        assertThat(asistenciaService.actualizar(antes.getId(), edicion).getHorasExtra()).isEqualByComparingTo("1");
    }

    @Test
    void unCambioConFechaPasadaRecalculaSoloLasAsistenciasDesdeEsaFecha() {
        cambioHorario.guardar(empresa.getId(), semana("8", null), HOY);
        Asistencia antes = nueveHoras(MARTES_ANTES);
        Asistencia despues = nueveHoras(MARTES_DESPUES);

        HorarioEmpresaDTO r = cambioHorario.guardar(empresa.getId(), semana("9", CAMBIO), HOY);

        assertThat(r.asistenciasRecalculadas()).isEqualTo(1);
        assertThat(extra(antes)).isEqualByComparingTo("1");
        assertThat(extra(despues)).isEqualByComparingTo("0");
    }

    @Test
    void unCambioNoPuedeRegirDentroDeUnaPlanillaCerrada() {
        cambioHorario.guardar(empresa.getId(), semana("8", null), HOY);
        cerrarPlanilla(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        Asistencia cerrada = nueveHoras(MARTES_DESPUES);

        assertThatThrownBy(() -> cambioHorario.guardar(empresa.getId(), semana("9", CAMBIO), HOY))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("30/11/2026").hasMessageContaining("01/12/2026");
        assertThat(extra(cerrada)).isEqualByComparingTo("1");
        assertThat(horarioService.obtener(empresa.getId(), HOY).vigenciaMinima()).isEqualTo(LocalDate.of(2026, 12, 1));

        HorarioEmpresaDTO r = cambioHorario.guardar(empresa.getId(), semana("9", LocalDate.of(2026, 12, 1)), HOY);
        assertThat(r.vigenteDesde()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(extra(cerrada)).isEqualByComparingTo("1");
    }

    @Test
    void elPrimerHorarioConPlanillasCerradasRigeDesdeElDiaSiguienteAlCierre() {
        cerrarPlanilla(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        HorarioEmpresaDTO r = cambioHorario.guardar(empresa.getId(), semana("9", null), HOY);

        assertThat(r.vigenteDesde()).isEqualTo(LocalDate.of(2026, 12, 1));
        // Antes regía el horario por defecto, y así sigue figurando en el historial.
        assertThat(r.versiones()).extracting(VersionHorarioDTO::porDefecto).containsExactly(true, false);
        assertThat(horarioService.diaDe(empresa.getId(), MARTES_DESPUES).horasJornada()).isEqualByComparingTo("8");
    }

    @Test
    void elHistorialMuestraAnteriorVigenteYProgramado() {
        cambioHorario.guardar(empresa.getId(), semana("8", null), HOY);
        cambioHorario.guardar(empresa.getId(), semana("9", CAMBIO), HOY);
        LocalDate enero = LocalDate.of(2027, 1, 4);
        HorarioEmpresaDTO r = cambioHorario.guardar(empresa.getId(), semana("7", enero), HOY);

        assertThat(r.versiones()).extracting(VersionHorarioDTO::estado).containsExactly("ANTERIOR", "VIGENTE", "PROGRAMADO");
        assertThat(r.versiones().get(0).vigenteDesde()).isNull();
        assertThat(r.versiones().get(0).vigenteHasta()).isEqualTo(CAMBIO.minusDays(1));
        assertThat(r.versiones().get(1).vigenteHasta()).isEqualTo(enero.minusDays(1));
        assertThat(r.vigenteDesde()).isEqualTo(CAMBIO);
        assertThat(r.horasSemanales()).isEqualByComparingTo("54");   // rige hoy el de 9 h, no el programado
        assertThat(r.hoy()).isEqualTo(HOY);

        HorarioEmpresaDTO sinProgramado = cambioHorario.cancelarProgramado(empresa.getId(), enero, HOY);
        assertThat(sinProgramado.versiones()).extracting(VersionHorarioDTO::estado).containsExactly("ANTERIOR", "VIGENTE");
        assertThat(horarioService.diaDe(empresa.getId(), enero).horasJornada()).isEqualByComparingTo("9");

        assertThatThrownBy(() -> cambioHorario.cancelarProgramado(empresa.getId(), CAMBIO, HOY))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void guardarDosVecesDesdeLaMismaFechaReemplazaEsaVersion() {
        cambioHorario.guardar(empresa.getId(), semana("8", null), HOY);
        cambioHorario.guardar(empresa.getId(), semana("9", CAMBIO), HOY);
        HorarioEmpresaDTO r = cambioHorario.guardar(empresa.getId(), semana("7", CAMBIO), HOY);

        assertThat(r.versiones()).hasSize(2);
        assertThat(horarioService.diaDe(empresa.getId(), MARTES_DESPUES).horasJornada()).isEqualByComparingTo("7");
    }
}
