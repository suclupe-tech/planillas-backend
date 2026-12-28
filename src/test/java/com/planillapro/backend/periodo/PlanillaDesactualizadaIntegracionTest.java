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
import com.planillapro.backend.concepto.ConceptoPlanillaService;
import com.planillapro.backend.concepto.dto.ConceptoPlanillaRequestDTO;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.horario.CambioHorarioService;
import com.planillapro.backend.horario.FeriadoService;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.FeriadoDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import com.planillapro.backend.planilla.DetallePlanillaService;
import com.planillapro.backend.planilla.dto.DetallePlanillaRequestDTO;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;
import com.planillapro.backend.vacacion.VacacionService;
import com.planillapro.backend.vacacion.dto.AcumulacionRequestDTO;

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
    @Autowired private ConceptoPlanillaService conceptos;
    @Autowired private VacacionService vacaciones;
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

    /** Lo que pasa en la demo y en diciembre: la gratificación se calcula antes que la mensual del mes. */
    @Test
    void laGratificacionNoSeMarcaSiLaMensualNoTraeIngresosVariables() {
        asistencias.crear(asistencia(MARTES, LocalTime.of(17, 0)));   // jornada normal: sin horas extra
        PeriodoPlanilla grati = periodo("Gratificación 2026-12", "GRATIFICACION",
                LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 31));
        detalles.generarPlanillaPeriodo(grati.getId());

        detalles.generarPlanillaPeriodo(noviembre.getId());   // primera vez: sueldo, aportes, quinta
        assertThat(estado(grati)).containsExactly(0, null);
    }

    private PeriodoPlanilla periodo(String nombre, String tipo, LocalDate inicio, LocalDate fin) {
        PeriodoPlanilla p = new PeriodoPlanilla();
        p.setEmpresa(empresa);
        p.setNombre(nombre);
        p.setTipo(tipo);
        p.setFechaInicio(inicio);
        p.setFechaFin(fin);
        return periodos.save(p);
    }

    /** Una planilla "ya calculada" sin pasar por el generador: basta con que tenga detalles. */
    private void conDetalle(PeriodoPlanilla p, Long conceptoId) {
        jdbc.update("INSERT INTO detalle_planilla (periodo_planilla_id, trabajador_id, concepto_planilla_id, tipo, monto)"
                + " VALUES (?, ?, ?, 'INGRESO', 100)", p.getId(), trabajador.getId(), conceptoId);
    }

    private static ConceptoPlanillaRequestDTO bono(boolean remunerativo, String descripcion) {
        ConceptoPlanillaRequestDTO r = new ConceptoPlanillaRequestDTO();
        r.setNombre("Bono de prueba");
        r.setTipo("INGRESO");
        r.setEsRemunerativo(remunerativo);
        r.setDescripcion(descripcion);
        return r;
    }

    @Test
    void cambiarComoSeCalculaUnConceptoMarcaLasPlanillasQueLoUsanOLoLeen() {
        Long bonoId = conceptos.crear(empresa.getId(), bono(true, null)).getId();
        DetallePlanillaRequestDTO d = new DetallePlanillaRequestDTO();
        d.setPeriodoPlanillaId(noviembre.getId());
        d.setTrabajadorId(trabajador.getId());
        d.setConceptoPlanillaId(bonoId);
        d.setMonto(new BigDecimal("300"));
        detalles.crear(d);
        detalles.generarPlanillaPeriodo(noviembre.getId());

        // Diciembre lo lee (quinta del año); marzo de 2028 está a más de 12 meses; un concepto ajeno no cuenta.
        PeriodoPlanilla diciembre = periodo("Mensual 2026-12", "MENSUAL", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        PeriodoPlanilla lejana = periodo("Mensual 2028-03", "MENSUAL", LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 31));
        Long otroBono = conceptos.crear(empresa.getId(), bonoConNombre("Otro bono")).getId();
        conDetalle(diciembre, otroBono);
        conDetalle(lejana, otroBono);

        conceptos.actualizar(bonoId, bono(true, "Solo cambia la descripción"));
        assertThat(estado()).containsExactly(0, null);

        conceptos.actualizar(bonoId, bono(false, null));
        String motivo = "cambió el concepto Bono de prueba (no remunerativo, afecto a quinta)";
        assertThat(estado()).containsExactly(1, motivo);
        assertThat(estado(diciembre)).containsExactly(1, motivo);
        assertThat(estado(lejana)).containsExactly(0, null);
    }

    private static ConceptoPlanillaRequestDTO bonoConNombre(String nombre) {
        ConceptoPlanillaRequestDTO r = bono(true, null);
        r.setNombre(nombre);
        return r;
    }

    @Test
    void unAcuerdoDeAcumulacionMarcaLasPlanillasDelTramoQueMueve() {
        // Ingreso 01/01/2024: el año 1 vence el 01/01/2026; acumulado, el 01/01/2027.
        detalles.generarPlanillaPeriodo(noviembre.getId());
        PeriodoPlanilla fuera = periodo("Mensual 2027-02", "MENSUAL", LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28));
        conDetalle(fuera, jdbc.queryForObject("SELECT id FROM concepto_planilla WHERE codigo = 'SUELDO_BASICO'", Long.class));

        Long id = vacaciones.registrarAcumulacion(trabajador.getId(),
                new AcumulacionRequestDTO(1, LocalDate.of(2025, 6, 1), null)).id();
        assertThat(estado()).containsExactly(1, "se registró la acumulación de vacaciones del año 1");
        assertThat(estado(fuera)).containsExactly(0, null);

        vacaciones.eliminarAcumulacion(trabajador.getId(), id);
        assertThat(estado()).containsExactly(2, "se eliminó la acumulación de vacaciones del año 1");
    }

    @Test
    void unConceptoUsadoEnUnaPlanillaCerradaNoCambiaLoQueDeclaraPeroSiSuNombre() {
        Long bonoId = conceptos.crear(empresa.getId(), bono(true, null)).getId();
        PeriodoPlanilla octubre = periodo("Mensual 2026-10", "MENSUAL", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
        conDetalle(octubre, bonoId);
        jdbc.update("UPDATE periodo_planilla SET estado = 'CERRADO' WHERE id = ?", octubre.getId());

        assertThatThrownBy(() -> conceptos.actualizar(bonoId, bono(false, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageStartingWith("Este concepto ya se usó en una planilla cerrada (Mensual 2026-10).");
        ConceptoPlanillaRequestDTO plame = bono(true, null);
        plame.setCodigoPlame("0917");
        assertThatThrownBy(() -> conceptos.actualizar(bonoId, plame)).hasMessageStartingWith("Este concepto ya se usó");

        assertThat(conceptos.actualizar(bonoId, bonoConNombre("Bono renombrado")).getNombre()).isEqualTo("Bono renombrado");
        em.flush();
        assertThat(jdbc.queryForObject("SELECT es_remunerativo FROM concepto_planilla WHERE id = ?", Boolean.class, bonoId)).isTrue();
    }
}
