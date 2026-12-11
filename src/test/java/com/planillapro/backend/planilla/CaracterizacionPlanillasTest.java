package com.planillapro.backend.planilla;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.Asistencia;
import com.planillapro.backend.asistencia.AsistenciaRepository;
import com.planillapro.backend.concepto.ConceptoPlanillaRepository;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.liquidacion.LiquidacionCese;
import com.planillapro.backend.liquidacion.LiquidacionCeseRepository;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.dto.BoletaPagoDetalleDTO;
import com.planillapro.backend.planilla.dto.BoletaPagoTrabajadorDTO;
import com.planillapro.backend.planilla.dto.DetallePlanillaRequestDTO;
import com.planillapro.backend.planilla.generacion.JornadaLaboral;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;
import com.planillapro.backend.vacacion.Vacacion;
import com.planillapro.backend.vacacion.VacacionRepository;

/**
 * Prueba de caracterización: fija lo que calculan hoy las planillas mensual, de gratificación,
 * de CTS y de liquidación para un año de una empresa ficticia. Sirve de red para reorganizar el
 * código: si un cambio altera algún monto u observación, el texto deja de coincidir.
 *
 * Si el cambio de resultado es intencional, revisa la diferencia en
 * target/caracterizacion-planillas-2027.txt y reemplaza con él el archivo esperado.
 */
@SpringBootTest
@Transactional
class CaracterizacionPlanillasTest {

    private static final String ESPERADO = "caracterizacion/planillas-2027.txt";

    @MockitoBean
    private AuthenticatedUserService authenticatedUserService;

    @Autowired private DetallePlanillaService servicio;
    @Autowired private BoletaPagoService boletas;
    @Autowired private BoletaPagoPdfService boletasPdf;
    @Autowired private JornadaLaboral jornadas;
    @Autowired private DetallePlanillaRepository detalles;
    @Autowired private EmpresaRepository empresas;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private TrabajadorRepository trabajadores;
    @Autowired private PeriodoPlanillaRepository periodos;
    @Autowired private VacacionRepository vacaciones;
    @Autowired private AsistenciaRepository asistencias;
    @Autowired private LiquidacionCeseRepository liquidaciones;
    @Autowired private ConceptoPlanillaRepository conceptos;

    private Empresa empresa;
    private final List<PeriodoPlanilla> generados = new ArrayList<>();
    private final StringBuilder salida = new StringBuilder();

    @BeforeEach
    void empresaFicticia() {
        empresa = new Empresa();
        empresa.setRuc("20999000111");
        empresa.setRazonSocial("CARACTERIZACION SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa = empresas.save(empresa);

        Usuario usuario = new Usuario();
        usuario.setEmpresa(empresa);
        usuario.setRol(roles.findByNombre("SUPER_ADMIN").orElseThrow());
        usuario.setNombres("Prueba");
        usuario.setApellidos("Caracterizacion");
        usuario.setEmail("caracterizacion@planillapro.test");
        usuario.setPassword("x");
        usuario = usuarios.save(usuario);

        when(authenticatedUserService.obtenerRolActual()).thenReturn("SUPER_ADMIN");
        when(authenticatedUserService.obtenerUsuarioActual()).thenReturn(usuario);
        when(authenticatedUserService.obtenerEmpresaIdActual()).thenReturn(empresa.getId());
    }

    @Test
    void unAnioDePlanillasDaLosMismosResultados() throws IOException {
        // AFP flujo, asignación familiar, vacaciones y horas extra.
        Trabajador ana = trabajador("70000001", "Rios Vega", "Ana", "3000", LocalDate.of(2024, 3, 1));
        ana.setSistemaPension("AFP");
        ana.setAfp("INTEGRA");
        ana.setTipoComisionAfp("FLUJO");
        ana.setTieneAsignacionFamiliar(true);
        ana = trabajadores.save(ana);
        // ONP, ingresa a mitad de febrero.
        Trabajador beto = trabajadores.save(trabajador("70000002", "Soto Lima", "Beto", "1500", LocalDate.of(2027, 2, 15)));
        // AFP mixta, sueldo con renta de quinta, años de vacaciones sin gozar; la despiden en mayo.
        Trabajador carla = trabajador("70000003", "Quispe Paz", "Carla", "6000", LocalDate.of(2023, 1, 1));
        carla.setSistemaPension("AFP");
        carla.setAfp("PRIMA");
        carla.setTipoComisionAfp("MIXTA");
        carla.setTipoContrato("INDETERMINADO");
        carla = trabajadores.save(carla);

        vacacion(ana, "2027-02-10", "2027-02-19");
        vacacion(carla, "2026-03-01", "2026-03-15");
        horasExtra(ana, "2027-02-03", "2.5");
        horasExtra(ana, "2027-03-04", "3");
        horasExtra(carla, "2027-01-20", "1");

        PeriodoPlanilla enero = mensual(1);
        PeriodoPlanilla febrero = mensual(2);
        PeriodoPlanilla marzo = mensual(3);
        PeriodoPlanilla abril = mensual(4);
        PeriodoPlanilla mayo = mensual(5);
        PeriodoPlanilla junio = mensual(6);
        PeriodoPlanilla julio = mensual(7);

        generar(enero);
        generar(febrero);
        // Conceptos manuales después de generar: recalculan al trabajador.
        manual(febrero, ana, "BONIFICACION", "500");
        manual(febrero, beto, "ADELANTO", "200");
        // Concepto manual antes de generar.
        manual(marzo, carla, "BONIFICACION", "800");
        generar(marzo);
        generar(abril);
        generar(periodo("CTS mayo 2027", "CTS", LocalDate.of(2026, 11, 1), LocalDate.of(2027, 4, 30)));

        carla.setEstado("INACTIVO");
        carla.setFechaCese(LocalDate.of(2027, 5, 20));
        carla.setMotivoCese("DESPIDO_ARBITRARIO");
        carla = trabajadores.save(carla);
        generar(mayo);
        generar(junio);
        generar(periodo("Gratificación julio 2027", "GRATIFICACION", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 6, 30)));
        generar(julio);

        PeriodoPlanilla liquidacion = periodo("Liquidación Quispe Paz, Carla", "LIQUIDACION",
                carla.getFechaIngreso(), carla.getFechaCese());
        liquidacion.setTrabajador(carla);
        liquidacion = periodos.save(liquidacion);
        LiquidacionCese cese = new LiquidacionCese();
        cese.setPeriodoPlanilla(liquidacion);
        cese.setTrabajador(carla);
        cese.setFechaCese(carla.getFechaCese());
        cese.setMotivoCese("DESPIDO_ARBITRARIO");
        cese.setDiasVacacionesPendientes(new BigDecimal("12"));
        liquidaciones.save(cese);
        generar(liquidacion);

        for (PeriodoPlanilla p : generados) {
            escribirLineas(p);
        }
        escribirBoleta(julio, ana);
        escribirBoleta(febrero, ana);
        escribirBoleta(liquidacion, carla);
        escribirJornada(febrero, ana);
        escribirJornada(marzo, ana);

        String actual = salida.toString();
        Path copia = Path.of("target", "caracterizacion-planillas-2027.txt");
        Files.createDirectories(copia.getParent());
        Files.writeString(copia, actual, StandardCharsets.UTF_8);

        String esperado = new ClassPathResource(ESPERADO).getContentAsString(StandardCharsets.UTF_8);
        assertThat(actual).isEqualTo(esperado);
    }

    /** Con muchos años de vacaciones vencidas, el detalle de la indemnización es largo y debe guardarse igual. */
    @Test
    void liquidaConSeisAniosDeVacacionesVencidas() {
        Trabajador diego = trabajador("70000004", "Luna Rojas", "Diego", "4000", LocalDate.of(2019, 1, 1));
        diego.setEstado("INACTIVO");
        diego.setFechaCese(LocalDate.of(2027, 5, 20));
        diego.setMotivoCese("RENUNCIA");
        diego = trabajadores.save(diego);

        PeriodoPlanilla liquidacion = periodo("Liquidación Luna Rojas, Diego", "LIQUIDACION",
                diego.getFechaIngreso(), diego.getFechaCese());
        liquidacion.setTrabajador(diego);
        liquidacion = periodos.save(liquidacion);
        LiquidacionCese cese = new LiquidacionCese();
        cese.setPeriodoPlanilla(liquidacion);
        cese.setTrabajador(diego);
        cese.setFechaCese(diego.getFechaCese());
        cese.setMotivoCese("RENUNCIA");
        liquidaciones.save(cese);

        servicio.generarPlanillaPeriodo(liquidacion.getId());
        detalles.flush();

        DetallePlanilla indemnizacion = detalles.findByPeriodoPlanillaId(liquidacion.getId()).stream()
                .filter(d -> "INDEMNIZACION_VACACIONAL".equals(d.getConceptoPlanilla().getCodigo()))
                .findFirst().orElseThrow();
        assertThat(indemnizacion.getObservacion()).hasSizeGreaterThan(250).contains("año 6 de servicio");
        // La boleta en PDF muestra una fila por año vencido.
        assertThat(boletasPdf.generarPdfBoleta(liquidacion.getId(), diego.getId())).isNotEmpty();
    }

    private void generar(PeriodoPlanilla periodo) {
        servicio.generarPlanillaPeriodo(periodo.getId());
        generados.add(periodo);
    }

    private void escribirLineas(PeriodoPlanilla periodo) {
        salida.append("== ").append(periodo.getNombre()).append('\n');
        detalles.findByPeriodoPlanillaId(periodo.getId()).stream()
                .sorted(Comparator.comparing((DetallePlanilla d) -> d.getTrabajador().getNumeroDocumento())
                        .thenComparing(d -> d.getConceptoPlanilla().getCodigo()))
                .forEach(d -> salida.append(d.getTrabajador().getNumeroDocumento()).append(' ')
                        .append(d.getConceptoPlanilla().getCodigo()).append(' ')
                        .append(d.getTipo()).append(' ')
                        .append(d.getMonto().setScale(2)).append(" | ")
                        .append(String.valueOf(d.getObservacion()).replace('\n', '/'))
                        .append('\n'));
    }

    private void escribirBoleta(PeriodoPlanilla periodo, Trabajador trabajador) {
        BoletaPagoTrabajadorDTO b = boletas.generarBoletaTrabajador(periodo.getId(), trabajador.getId());
        salida.append("== Boleta ").append(periodo.getNombre()).append(' ').append(trabajador.getNumeroDocumento())
                .append('\n')
                .append("ingresos: ").append(codigos(b.getIngresos())).append('\n')
                .append("descuentos: ").append(codigos(b.getDescuentos())).append('\n')
                .append("aportes: ").append(codigos(b.getAportesEmpleador())).append('\n')
                .append("totales: ").append(b.getTotalIngresos()).append(' ').append(b.getTotalDescuentos())
                .append(' ').append(b.getNetoPagar()).append(' ').append(b.getTotalAportesEmpleador()).append('\n')
                .append("dias: ").append(b.getDiasLaborados()).append(" horas extra: ").append(b.getHorasExtra())
                .append('\n');
    }

    private void escribirJornada(PeriodoPlanilla periodo, Trabajador trabajador) {
        var jornada = jornadas.jornadaMes(periodo, trabajador);
        salida.append("== Jornada ").append(periodo.getNombre()).append(' ').append(trabajador.getNumeroDocumento())
                .append('\n')
                .append("dias trabajo: ").append(jornada.diasTrabajo())
                .append(" horas extra: ").append(jornada.horasExtra())
                .append('\n');
    }

    private static String codigos(List<BoletaPagoDetalleDTO> lineas) {
        return lineas.stream().map(BoletaPagoDetalleDTO::getConceptoCodigo).collect(Collectors.joining(","));
    }

    private Trabajador trabajador(String dni, String apellidos, String nombres, String sueldo, LocalDate ingreso) {
        Trabajador t = new Trabajador();
        t.setEmpresa(empresa);
        t.setTipoDocumento("DNI");
        t.setNumeroDocumento(dni);
        t.setApellidos(apellidos);
        t.setNombres(nombres);
        t.setSueldoBase(new BigDecimal(sueldo));
        t.setFechaIngreso(ingreso);
        return t;
    }

    private PeriodoPlanilla mensual(int mes) {
        LocalDate inicio = LocalDate.of(2027, mes, 1);
        return periodo("Mensual 2027-" + mes, "MENSUAL", inicio, inicio.withDayOfMonth(inicio.lengthOfMonth()));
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

    private void vacacion(Trabajador t, String inicio, String fin) {
        Vacacion v = new Vacacion();
        v.setEmpresaId(empresa.getId());
        v.setTrabajadorId(t.getId());
        v.setFechaInicio(LocalDate.parse(inicio));
        v.setFechaFin(LocalDate.parse(fin));
        v.setDias((int) (v.getFechaFin().toEpochDay() - v.getFechaInicio().toEpochDay()) + 1);
        vacaciones.save(v);
    }

    private void horasExtra(Trabajador t, String fecha, String horas) {
        Asistencia a = new Asistencia();
        a.setEmpresaId(empresa.getId());
        a.setTrabajadorId(t.getId());
        a.setFecha(LocalDate.parse(fecha));
        a.setHorasTrabajadas(new BigDecimal("8").add(new BigDecimal(horas)));
        a.setHorasExtra(new BigDecimal(horas));
        a.setEstado("PRESENTE");
        asistencias.save(a);
    }

    private void manual(PeriodoPlanilla periodo, Trabajador t, String codigo, String monto) {
        DetallePlanillaRequestDTO r = new DetallePlanillaRequestDTO();
        r.setPeriodoPlanillaId(periodo.getId());
        r.setTrabajadorId(t.getId());
        r.setConceptoPlanillaId(conceptos.findByCodigo(codigo).orElseThrow().getId());
        r.setMonto(new BigDecimal(monto));
        servicio.crear(r);
    }
}
