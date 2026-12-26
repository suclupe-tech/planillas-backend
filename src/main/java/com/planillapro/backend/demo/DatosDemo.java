package com.planillapro.backend.demo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.Asistencia;
import com.planillapro.backend.asistencia.AsistenciaRepository;
import com.planillapro.backend.horario.HorarioEmpresaService;
import com.planillapro.backend.concepto.ConceptoPlanillaRepository;
import com.planillapro.backend.cumpleanos.CumpleanosService;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.DetallePlanillaService;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.dto.DetallePlanillaRequestDTO;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;
import com.planillapro.backend.vacacion.AcumulacionVacaciones;
import com.planillapro.backend.vacacion.AcumulacionVacacionesRepository;
import com.planillapro.backend.vacacion.Vacacion;
import com.planillapro.backend.vacacion.VacacionRepository;

/**
 * Datos ficticios para la demo pública. Solo se activa con el perfil "demo"
 * (SPRING_PROFILES_ACTIVE=demo). En cada arranque borra los datos de las empresas y los carga de nuevo,
 * todo en una transacción (ver {@link ReinicioDemo}); si la empresa demo ya existe y no se reinicia,
 * no hace nada.
 * Todas las personas, la empresa, los DNI y los CUSPP son inventados.
 */
@Component
@Profile("demo")
public class DatosDemo implements ApplicationRunner {

    static final String RUC_DEMO = "20999888777";
    static final String RUC_PLATAFORMA = "20999888700";

    private static final Logger log = LoggerFactory.getLogger(DatosDemo.class);

    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final TrabajadorRepository trabajadores;
    private final PeriodoPlanillaRepository periodos;
    private final VacacionRepository vacaciones;
    private final AcumulacionVacacionesRepository acumulaciones;
    private final AsistenciaRepository asistencias;
    private final ConceptoPlanillaRepository conceptos;
    private final DetallePlanillaService planillas;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String emailPlataforma;
    private final String password;
    private final DataSource dataSource;
    private final boolean reiniciar;

    public DatosDemo(EmpresaRepository empresas, UsuarioRepository usuarios, RolRepository roles,
                     TrabajadorRepository trabajadores, PeriodoPlanillaRepository periodos,
                     VacacionRepository vacaciones, AcumulacionVacacionesRepository acumulaciones,
                     AsistenciaRepository asistencias,
                     ConceptoPlanillaRepository conceptos, DetallePlanillaService planillas,
                     PasswordEncoder passwordEncoder,
                     @Value("${app.demo.email:demo@planillapro.pe}") String email,
                     @Value("${app.demo.email-plataforma:plataforma@planillapro.pe}") String emailPlataforma,
                     @Value("${app.demo.password:}") String password,
                     DataSource dataSource,
                     @Value("${app.demo.reiniciar:true}") boolean reiniciar) {
        this.dataSource = dataSource;
        this.reiniciar = reiniciar;
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.roles = roles;
        this.trabajadores = trabajadores;
        this.periodos = periodos;
        this.vacaciones = vacaciones;
        this.acumulaciones = acumulaciones;
        this.asistencias = asistencias;
        this.conceptos = conceptos;
        this.planillas = planillas;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.emailPlataforma = emailPlataforma;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!reiniciar) {
            log.info("Reinicio de la demo desactivado (DEMO_REINICIAR=false)");
        } else if (ReinicioDemo.tieneEmpresasReales(dataSource)) {
            log.warn("La base tiene empresas que no son la demo: no se borra nada");
        } else {
            // Misma transacción que la carga: la versión anterior del servidor no ve la base vacía.
            ReinicioDemo.borrarDatos(new JdbcTemplate(dataSource));
            log.info("Datos de la demo borrados para cargarlos de nuevo");
        }
        if (empresas.findByRuc(RUC_DEMO).isPresent()) {
            log.info("Datos demo ya cargados");
            return;
        }
        if (password.length() < 10) {
            throw new IllegalStateException("Define DEMO_PASSWORD (mínimo 10 caracteres) para cargar la demo");
        }

        Empresa empresa = new Empresa();
        empresa.setRuc(RUC_DEMO);
        empresa.setRazonSocial("COMERCIAL ANDINA DEMO S.A.C.");
        empresa.setNombreComercial("Comercial Andina (demo)");
        empresa.setDireccion("Av. Ejemplo 123, Lima");
        empresa.setRepresentanteLegal("Rosa Ejemplo Ficticia");
        empresa.setRepresentanteTipoDocumento("DNI");
        empresa.setRepresentanteNumeroDocumento("00000001");
        empresa.setRegimenLaboral("GENERAL");
        empresa = empresas.save(empresa);

        Usuario usuario = new Usuario();
        usuario.setEmpresa(empresa);
        usuario.setRol(roles.findByNombre("ADMIN_EMPRESA").orElseThrow());
        usuario.setNombres("Usuario");
        usuario.setApellidos("Demo");
        usuario.setEmail(email);
        usuario.setPassword(passwordEncoder.encode(password));
        usuario = usuarios.save(usuario);

        // Los servicios registran la auditoría a nombre del usuario en sesión.
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(usuario, null, List.of()));
        try {
            cargarPlanillas(empresa);
        } finally {
            SecurityContextHolder.clearContext();
        }
        crearPlataforma();
        log.info("Datos demo cargados. Usuarios: {} y {}", email, emailPlataforma);
    }

    /**
     * El operador del SaaS: una empresa propia (no aparece como cliente) y un SUPER_ADMIN
     * con la misma contraseña de la demo, para mostrar el panel de empresas clientes.
     */
    private void crearPlataforma() {
        Empresa plataforma = new Empresa();
        plataforma.setRuc(RUC_PLATAFORMA);
        plataforma.setRazonSocial("PLANILLAPRO SAAS DEMO S.A.C.");
        plataforma.setNombreComercial("PlanillaPro (plataforma)");
        plataforma.setRegimenLaboral("GENERAL");
        plataforma = empresas.save(plataforma);

        Usuario operador = new Usuario();
        operador.setEmpresa(plataforma);
        operador.setRol(roles.findByNombre("SUPER_ADMIN").orElseThrow());
        operador.setNombres("Operador");
        operador.setApellidos("Plataforma");
        operador.setEmail(emailPlataforma);
        operador.setPassword(passwordEncoder.encode(password));
        usuarios.save(operador);
    }

    private void cargarPlanillas(Empresa empresa) {
        Trabajador lucia = trabajador(empresa, "90000001", "Torres Medina", "Lucía", "F", "Jefa de ventas", "Ventas",
                "4500", LocalDate.of(2021, 3, 1), "AFP", "INTEGRA", "FLUJO", true);
        Trabajador marco = trabajador(empresa, "90000002", "Huamán Paredes", "Marco", "M", "Vendedor", "Ventas",
                "1800", LocalDate.of(2023, 8, 15), "ONP", null, null, false);
        Trabajador sofia = trabajador(empresa, "90000003", "Castillo Ramos", "Sofía", "F", "Contadora", "Finanzas",
                "6500", LocalDate.of(2019, 6, 1), "AFP", "PRIMA", "MIXTA", true);
        Trabajador jorge = trabajador(empresa, "90000004", "Quispe Mamani", "Jorge", "M", "Almacenero", "Logística",
                "1500", LocalDate.of(2024, 2, 1), "AFP", "HABITAT", "FLUJO", true);
        Trabajador ana = trabajador(empresa, "90000005", "Flores Vega", "Ana", "F", "Asistente administrativa",
                "Administración", "2200", LocalDate.of(2026, 9, 16), "ONP", null, null, false);
        Trabajador diego = trabajador(empresa, "90000006", "Ramírez Soto", "Diego", "M", "Cajero", "Ventas",
                "1700", LocalDate.of(2024, 12, 1), "ONP", null, null, false);

        // Datos para el T-Registro (Tablas 9 y 30 de SUNAT).
        datosSunat(lucia, "EMPLEADO", "361002", "13", "DEMO00000001");   // Supervisor de ventas · universitaria completa
        datosSunat(marco, "EMPLEADO", "575001", "07", null);             // Dependiente de tienda · secundaria completa
        datosSunat(sofia, "EMPLEADO", "251003", "15", "DEMO00000003");   // Contador · titulado
        datosSunat(jorge, "OBRERO", "421001", "07", "DEMO00000004");     // Almacenero · secundaria completa
        datosSunat(ana, "EMPLEADO", "462001", "09", null);               // Auxiliar de oficina · técnica completa
        datosSunat(diego, "EMPLEADO", "575001", "07", null);             // Dependiente de tienda · secundaria completa

        // Cumpleaños relativos al día del arranque (hora de Perú), para que la campana siempre muestre algo:
        // Ana cumple hoy y Marco en 3 días. Edades múltiplos de 4 para que un 29 de febrero también funcione.
        LocalDate hoy = LocalDate.now(CumpleanosService.ZONA_PERU);
        ana.setFechaNacimiento(hoy.minusYears(28));
        marco.setFechaNacimiento(hoy.plusDays(3).minusYears(32));
        trabajadores.save(ana);
        trabajadores.save(marco);

        // Cada año de servicio se goza dentro de su plazo (algunos en dos partes de 15 días),
        // así la demo no muestra vacaciones vencidas. Quedan pendientes solo las del año en curso.
        vacacion(empresa, lucia, "2022-08-01", "2022-08-15");
        vacacion(empresa, lucia, "2023-01-09", "2023-01-23");
        vacacion(empresa, lucia, "2023-07-03", "2023-08-01");
        vacacion(empresa, lucia, "2024-07-15", "2024-07-29");
        vacacion(empresa, lucia, "2025-01-06", "2025-01-20");
        vacacion(empresa, lucia, "2025-07-14", "2025-08-12");
        vacacion(empresa, lucia, "2026-10-05", "2026-10-14");

        vacacion(empresa, marco, "2025-02-03", "2025-03-04");
        vacacion(empresa, marco, "2026-02-02", "2026-02-16");
        vacacion(empresa, marco, "2026-07-06", "2026-07-20");

        vacacion(empresa, sofia, "2021-01-04", "2021-02-02");
        vacacion(empresa, sofia, "2022-01-03", "2022-02-01");
        vacacion(empresa, sofia, "2023-01-02", "2023-01-31");
        vacacion(empresa, sofia, "2024-01-02", "2024-01-31");
        vacacion(empresa, sofia, "2025-01-06", "2025-02-04");
        vacacion(empresa, sofia, "2026-01-05", "2026-01-19");
        vacacion(empresa, sofia, "2026-04-06", "2026-04-20");
        vacacion(empresa, sofia, "2026-11-16", "2026-11-30");

        // A Jorge le quedan 15 días que vencen el 31/01/2027: la lista muestra el aviso "por vencer".
        vacacion(empresa, jorge, "2025-07-21", "2025-08-04");
        vacacion(empresa, jorge, "2025-12-22", "2026-01-05");
        vacacion(empresa, jorge, "2026-08-03", "2026-08-17");

        // Diego gozó 10 días de su primer año y firmó un acuerdo para acumular el resto con el siguiente
        // (DL 713, art. 18). Sin el acuerdo, sus 20 días vencerían el 30/11/2026 y la planilla de diciembre
        // pagaría la indemnización vacacional; con él, el plazo pasa al 30/11/2027.
        vacacion(empresa, diego, "2026-03-02", "2026-03-11");
        AcumulacionVacaciones acuerdo = new AcumulacionVacaciones();
        acuerdo.setEmpresaId(empresa.getId());
        acuerdo.setTrabajadorId(diego.getId());
        acuerdo.setAnioServicio(1);
        acuerdo.setFechaAcuerdo(LocalDate.of(2026, 6, 15));
        acuerdo.setObservacion("Acuerdo escrito firmado por ambas partes");
        acumulaciones.save(acuerdo);

        horasExtra(empresa, jorge, "2026-11-04", "2");
        horasExtra(empresa, jorge, "2026-11-11", "3");
        horasExtra(empresa, marco, "2026-11-20", "1.5");
        // Marco trabajó el domingo 15/11 de 8:00 a 13:00: se paga aparte, al 100 %.
        trabajoDescanso(empresa, marco, "2026-11-15");
        // Jorge trabajó 5 h el feriado del 08/12 (Inmaculada Concepción), de 8:00 a 14:00 con 1 h de
        // refrigerio: también va al 100 %.
        trabajoDescanso(empresa, jorge, "2026-12-08");
        // Lucía trabajó el domingo 29/11 y descansó el miércoles 25/11 de esa misma semana: no lleva recargo.
        Asistencia compensada = trabajoDescanso(empresa, lucia, "2026-11-29");
        compensada.setFechaDescansoSustitutorio(LocalDate.of(2026, 11, 25));
        asistencias.save(compensada);

        PeriodoPlanilla setiembre = mensual(empresa, 9, "Setiembre");
        PeriodoPlanilla octubre = mensual(empresa, 10, "Octubre");
        PeriodoPlanilla noviembre = mensual(empresa, 11, "Noviembre");
        PeriodoPlanilla diciembre = mensual(empresa, 12, "Diciembre");
        PeriodoPlanilla cts = periodo(empresa, "CTS noviembre 2026", TipoPlanilla.CTS,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 10, 31));
        PeriodoPlanilla gratificacion = periodo(empresa, "Gratificación diciembre 2026", TipoPlanilla.GRATIFICACION,
                LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 31));

        generar(setiembre);
        generar(octubre);
        manual(noviembre, marco, "COMISION", "650");
        manual(noviembre, lucia, "BONIFICACION", "400");
        manual(noviembre, jorge, "ADELANTO", "300");
        generar(noviembre);
        generar(cts);
        // Diciembre y su gratificación se leen entre sí: la gratificación toma los ingresos variables de
        // diciembre, y la quinta de diciembre toma la gratificación pagada en el mes. Por eso diciembre
        // va antes y se recalcula después (sus variables no cambian, así que la gratificación queda al día).
        generar(diciembre);
        generar(gratificacion);
        generar(diciembre);

        cerrar(setiembre);
        cerrar(octubre);
    }

    private Trabajador trabajador(Empresa empresa, String dni, String apellidos, String nombres, String sexo,
                                  String cargo, String area, String sueldo, LocalDate ingreso,
                                  String pension, String afp, String comision, boolean hijos) {
        Trabajador t = new Trabajador();
        t.setEmpresa(empresa);
        t.setTipoDocumento("DNI");
        t.setNumeroDocumento(dni);
        t.setCodigoMarcacion("1000" + dni.substring(6));
        t.setApellidos(apellidos);
        t.setNombres(nombres);
        t.setSexo(sexo);
        t.setCargo(cargo);
        t.setArea(area);
        t.setTipoContrato("INDETERMINADO");
        t.setSueldoBase(new BigDecimal(sueldo));
        t.setFechaIngreso(ingreso);
        t.setFechaNacimiento(ingreso.minusYears(28));
        t.setSistemaPension(pension);
        t.setAfp(afp);
        t.setTipoComisionAfp(comision);
        t.setTieneAsignacionFamiliar(hijos);
        return trabajadores.save(t);
    }

    private void datosSunat(Trabajador t, String categoria, String ocupacion, String educacion, String cuspp) {
        t.setCategoriaOcupacional(categoria);
        t.setOcupacionCodigo(ocupacion);
        t.setSituacionEducativa(educacion);
        t.setCuspp(cuspp);
        trabajadores.save(t);
    }

    private PeriodoPlanilla mensual(Empresa empresa, int mes, String nombreMes) {
        LocalDate inicio = LocalDate.of(2026, mes, 1);
        return periodo(empresa, "Planilla " + nombreMes + " 2026", TipoPlanilla.MENSUAL,
                inicio, inicio.withDayOfMonth(inicio.lengthOfMonth()));
    }

    private PeriodoPlanilla periodo(Empresa empresa, String nombre, String tipo, LocalDate inicio, LocalDate fin) {
        PeriodoPlanilla p = new PeriodoPlanilla();
        p.setEmpresa(empresa);
        p.setNombre(nombre);
        p.setTipo(tipo);
        p.setFechaInicio(inicio);
        p.setFechaFin(fin);
        return periodos.save(p);
    }

    private void generar(PeriodoPlanilla periodo) {
        planillas.generarPlanillaPeriodo(periodo.getId());
    }

    private void cerrar(PeriodoPlanilla periodo) {
        periodo.setEstado("CERRADO");
        periodos.save(periodo);
    }

    private void vacacion(Empresa empresa, Trabajador t, String inicio, String fin) {
        Vacacion v = new Vacacion();
        v.setEmpresaId(empresa.getId());
        v.setTrabajadorId(t.getId());
        v.setFechaInicio(LocalDate.parse(inicio));
        v.setFechaFin(LocalDate.parse(fin));
        v.setDias((int) (v.getFechaFin().toEpochDay() - v.getFechaInicio().toEpochDay()) + 1);
        vacaciones.save(v);
    }

    private void horasExtra(Empresa empresa, Trabajador t, String fecha, String horas) {
        Asistencia a = new Asistencia();
        a.setEmpresaId(empresa.getId());
        a.setTrabajadorId(t.getId());
        a.setFecha(LocalDate.parse(fecha));
        a.setHoraEntrada(LocalTime.of(8, 0));
        a.setHoraSalida(LocalTime.of(17, 0).plusMinutes((long) (Double.parseDouble(horas) * 60)));
        a.setHorasTrabajadas(new BigDecimal("8").add(new BigDecimal(horas)));
        a.setHorasExtra(new BigDecimal(horas));
        a.setEstado("ASISTIO");
        asistencias.save(a);
    }

    /**
     * 5 horas en un día de descanso o feriado. El domingo no tiene refrigerio en el horario por defecto, pero
     * un feriado entre semana conserva el refrigerio de ese día (60 min): ahí se sale una hora más tarde para
     * que las horas guardadas coincidan con las que calcula el sistema al editar o recalcular.
     */
    private Asistencia trabajoDescanso(Empresa empresa, Trabajador t, String fecha) {
        Asistencia a = new Asistencia();
        a.setEmpresaId(empresa.getId());
        a.setTrabajadorId(t.getId());
        a.setFecha(LocalDate.parse(fecha));
        a.setHoraEntrada(LocalTime.of(8, 0));
        int refrigerio = HorarioEmpresaService.diaPorDefecto(a.getFecha().getDayOfWeek().getValue()).minutosRefrigerio();
        a.setHoraSalida(LocalTime.of(13, 0).plusMinutes(refrigerio));
        a.setHorasTrabajadas(new BigDecimal("5"));
        a.setHorasExtra(BigDecimal.ZERO);
        a.setHorasDescanso(new BigDecimal("5"));
        a.setEstado("ASISTIO");
        return asistencias.save(a);
    }

    private void manual(PeriodoPlanilla periodo, Trabajador t, String codigo, String monto) {
        DetallePlanillaRequestDTO r = new DetallePlanillaRequestDTO();
        r.setPeriodoPlanillaId(periodo.getId());
        r.setTrabajadorId(t.getId());
        r.setConceptoPlanillaId(conceptos.findByCodigo(codigo).orElseThrow().getId());
        r.setMonto(new BigDecimal(monto));
        planillas.crear(r);
    }
}
