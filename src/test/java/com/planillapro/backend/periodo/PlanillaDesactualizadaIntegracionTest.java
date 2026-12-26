package com.planillapro.backend.periodo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.AsistenciaService;
import com.planillapro.backend.asistencia.dto.AsistenciaRequestDTO;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.horario.CambioHorarioService;
import com.planillapro.backend.horario.FeriadoService;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.FeriadoDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import com.planillapro.backend.planilla.DetallePlanillaService;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

import jakarta.persistence.EntityManager;

/**
 * Una planilla abierta ya generada avisa cuando algo de sus fechas cambia después, y no se deja
 * cerrar hasta volver a generarla. Contra PostgreSQL real.
 */
@SpringBootTest
@Transactional
class PlanillaDesactualizadaIntegracionTest {

    private static final LocalDate MARTES = LocalDate.of(2026, 11, 10);

    @MockitoBean private AuthenticatedUserService authenticatedUserService;
    @Autowired private AsistenciaService asistencias;
    @Autowired private CambioHorarioService cambioHorario;
    @Autowired private FeriadoService feriados;
    @Autowired private DetallePlanillaService detalles;
    @Autowired private PeriodoPlanillaService periodosService;
    @Autowired private PeriodoPlanillaRepository periodos;
    @Autowired private EmpresaRepository empresas;
    @Autowired private TrabajadorRepository trabajadores;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;

    private Empresa empresa;
    private Trabajador trabajador;
    private PeriodoPlanilla noviembre;

    @BeforeEach
    void datos() {
        empresa = new Empresa();
        empresa.setRuc("20999000711");
        empresa.setRazonSocial("PLANILLA AL DIA SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa = empresas.save(empresa);

        trabajador = new Trabajador();
        trabajador.setEmpresa(empresa);
        trabajador.setTipoDocumento("DNI");
        trabajador.setNumeroDocumento("70000711");
        trabajador.setNombres("Lucia");
        trabajador.setApellidos("Ficticia Planilla");
        trabajador.setSueldoBase(new BigDecimal("2400"));
        trabajador.setFechaIngreso(LocalDate.of(2024, 1, 1));
        trabajador = trabajadores.save(trabajador);

        Usuario rrhh = new Usuario();
        rrhh.setEmpresa(empresa);
        rrhh.setRol(roles.findByNombre("RRHH").orElseThrow());
        rrhh.setNombres("Pedro");
        rrhh.setApellidos("Ficticio Rrhh");
        rrhh.setEmail("rrhh.planilla.aldia@ficticio.pe");
        rrhh.setPassword("x");
        rrhh = usuarios.save(rrhh);
        when(authenticatedUserService.obtenerUsuarioActual()).thenReturn(rrhh);
        when(authenticatedUserService.obtenerRolActual()).thenReturn("RRHH");
        when(authenticatedUserService.obtenerEmpresaIdActual()).thenReturn(empresa.getId());

        noviembre = new PeriodoPlanilla();
        noviembre.setEmpresa(empresa);
        noviembre.setNombre("Mensual 2026-11");
        noviembre.setTipo("MENSUAL");
        noviembre.setFechaInicio(LocalDate.of(2026, 11, 1));
        noviembre.setFechaFin(LocalDate.of(2026, 11, 30));
        noviembre = periodos.save(noviembre);
    }

    private AsistenciaRequestDTO asistencia(LocalDate fecha, LocalTime salida) {
        AsistenciaRequestDTO r = new AsistenciaRequestDTO();
        r.setEmpresaId(empresa.getId());
        r.setTrabajadorId(trabajador.getId());
        r.setFecha(fecha);
        r.setHoraEntrada(LocalTime.of(8, 0));
        r.setHoraSalida(salida);
        r.setEstado("ASISTIO");
        return r;
    }

    /** [cambios pendientes, último cambio], tal como está en la base. */
    private List<Object> estado() {
        return estado(noviembre);
    }

    private List<Object> estado(PeriodoPlanilla periodo) {
        Map<String, Object> f = jdbc.queryForMap(
                "SELECT cambios_pendientes, ultimo_cambio, desactualizada_desde FROM periodo_planilla WHERE id = ?",
                periodo.getId());
        assertThat(f.get("desactualizada_desde") != null).isEqualTo(((Integer) f.get("cambios_pendientes")) > 0);
        List<Object> r = new ArrayList<>();
        r.add(f.get("cambios_pendientes"));
        r.add(f.get("ultimo_cambio"));
        return r;
    }

    private void cerrar() {
        em.flush();
        em.clear(); // como una petición nueva: lee la marca de la base
        periodosService.cerrar(noviembre.getId());
    }

    @Test
    void unCambioDespuesDeGenerarAvisaYBloqueaElCierreHastaVolverAGenerar() {
        Long id = asistencias.crear(asistencia(MARTES, LocalTime.of(17, 0))).getId();
        assertThat(estado()).containsExactly(0, null);          // aún no se generó: no hay nada que avisar

        detalles.generarPlanillaPeriodo(noviembre.getId());
        assertThat(estado()).containsExactly(0, null);

        asistencias.actualizar(id, asistencia(MARTES, LocalTime.of(17, 0)));   // sin cambios
        assertThat(estado()).containsExactly(0, null);

        asistencias.crear(asistencia(LocalDate.of(2026, 12, 2), LocalTime.of(19, 0)));  // otro mes
        assertThat(estado()).containsExactly(0, null);

        asistencias.actualizar(id, asistencia(MARTES, LocalTime.of(19, 0)));
        assertThat(estado()).containsExactly(1, "se editó una asistencia del 10/11/2026");

        assertThatThrownBy(this::cerrar)
                .isInstanceOf(BusinessException.class)
                .hasMessage("Hubo 1 cambio después de calcular esta planilla (el último: se editó una asistencia"
                        + " del 10/11/2026). Vuelve a calcularla antes de cerrarla, para que pague con los datos actuales.");

        detalles.generarPlanillaPeriodo(noviembre.getId());
        assertThat(estado()).containsExactly(0, null);
        cerrar();
        em.flush();
        assertThat(jdbc.queryForObject("SELECT estado FROM periodo_planilla WHERE id = ?", String.class,
                noviembre.getId())).isEqualTo("CERRADO");
    }

    @Test
    void elHorarioYLosFeriadosTambienLaDesactualizan() {
        detalles.generarPlanillaPeriodo(noviembre.getId());
        List<DiaHorarioDTO> dias = new ArrayList<>();
        for (int d = 1; d <= 7; d++) {
            dias.add(d == 7 ? new DiaHorarioDTO(d, BigDecimal.ZERO, 0) : new DiaHorarioDTO(d, new BigDecimal("8"), 60));
        }
        cambioHorario.guardar(empresa.getId(), HorarioEmpresaDTO.pedido(dias, LocalDate.of(2026, 11, 1)));
        assertThat(estado()).containsExactly(0, null);   // igual al horario por defecto: no cambia nada

        dias.set(5, new DiaHorarioDTO(6, BigDecimal.ZERO, 0));
        cambioHorario.guardar(empresa.getId(), HorarioEmpresaDTO.pedido(dias, LocalDate.of(2026, 11, 1)));
        assertThat(estado()).containsExactly(1, "cambió el horario desde el 01/11/2026");

        feriados.crear(empresa.getId(), new FeriadoDTO(null, MARTES, "Aniversario de prueba", false));
        assertThat(estado()).containsExactly(2, "se agregó el feriado del 10/11/2026");
    }

    @Test
    void laGratificacionSeMarcaCuandoLaMensualQueUsaCambiaDeMontosNoAntes() {
        Long id = asistencias.crear(asistencia(MARTES, LocalTime.of(17, 0))).getId();
        detalles.generarPlanillaPeriodo(noviembre.getId());

        PeriodoPlanilla grati = new PeriodoPlanilla();
        grati.setEmpresa(empresa);
        grati.setNombre("Gratificación 2026-12");
        grati.setTipo("GRATIFICACION");
        grati.setFechaInicio(LocalDate.of(2026, 7, 1));
        grati.setFechaFin(LocalDate.of(2026, 12, 31));
        grati = periodos.save(grati);
        detalles.generarPlanillaPeriodo(grati.getId());

        asistencias.actualizar(id, asistencia(MARTES, LocalTime.of(19, 0)));  // 2 h extra
        assertThat(estado()).containsExactly(1, "se editó una asistencia del 10/11/2026");
        assertThat(estado(grati)).containsExactly(0, null);   // aún no: la mensual no ha cambiado

        detalles.generarPlanillaPeriodo(noviembre.getId());   // ahora paga 2 h extra
        assertThat(estado()).containsExactly(0, null);
        assertThat(estado(grati)).containsExactly(1, "se recalculó la Mensual 2026-11");

        detalles.generarPlanillaPeriodo(noviembre.getId());   // mismos montos: no vuelve a marcarla
        assertThat(estado(grati)).containsExactly(1, "se recalculó la Mensual 2026-11");

        detalles.generarPlanillaPeriodo(grati.getId());
        assertThat(estado(grati)).containsExactly(0, null);
    }
}
