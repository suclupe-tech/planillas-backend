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
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.Asistencia;
import com.planillapro.backend.asistencia.AsistenciaRepository;
import com.planillapro.backend.concepto.ConceptoPlanillaRepository;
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
import com.planillapro.backend.vacacion.Vacacion;
import com.planillapro.backend.vacacion.VacacionRepository;

/**
 * Datos ficticios para la demo pública. Solo se activa con el perfil "demo"
 * (SPRING_PROFILES_ACTIVE=demo) y solo la primera vez: si la empresa demo ya existe, no hace nada.
 * Todas las personas y la empresa son inventadas.
 */
@Component
@Profile("demo")
public class DatosDemo implements ApplicationRunner {

    static final String RUC_DEMO = "20999888777";

    private static final Logger log = LoggerFactory.getLogger(DatosDemo.class);

    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final TrabajadorRepository trabajadores;
    private final PeriodoPlanillaRepository periodos;
    private final VacacionRepository vacaciones;
    private final AsistenciaRepository asistencias;
    private final ConceptoPlanillaRepository conceptos;
    private final DetallePlanillaService planillas;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public DatosDemo(EmpresaRepository empresas, UsuarioRepository usuarios, RolRepository roles,
                     TrabajadorRepository trabajadores, PeriodoPlanillaRepository periodos,
                     VacacionRepository vacaciones, AsistenciaRepository asistencias,
                     ConceptoPlanillaRepository conceptos, DetallePlanillaService planillas,
                     PasswordEncoder passwordEncoder,
                     @Value("${app.demo.email:demo@planillapro.pe}") String email,
                     @Value("${app.demo.password:}") String password) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.roles = roles;
        this.trabajadores = trabajadores;
        this.periodos = periodos;
        this.vacaciones = vacaciones;
        this.asistencias = asistencias;
        this.conceptos = conceptos;
        this.planillas = planillas;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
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
        log.info("Datos demo cargados. Usuario: {}", email);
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

        vacacion(empresa, lucia, "2026-10-05", "2026-10-14");
        vacacion(empresa, sofia, "2026-11-16", "2026-11-30");
        horasExtra(empresa, jorge, "2026-11-04", "2");
        horasExtra(empresa, jorge, "2026-11-11", "3");
        horasExtra(empresa, marco, "2026-11-20", "1.5");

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

    private void manual(PeriodoPlanilla periodo, Trabajador t, String codigo, String monto) {
        DetallePlanillaRequestDTO r = new DetallePlanillaRequestDTO();
        r.setPeriodoPlanillaId(periodo.getId());
        r.setTrabajadorId(t.getId());
        r.setConceptoPlanillaId(conceptos.findByCodigo(codigo).orElseThrow().getId());
        r.setMonto(new BigDecimal(monto));
        planillas.crear(r);
    }
}
