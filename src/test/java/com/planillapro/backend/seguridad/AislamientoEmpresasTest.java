package com.planillapro.backend.seguridad;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
/**
 * Con el administrador de la empresa A se pide, por cada ruta que recibe un id, un dato de la empresa B
 * (y pares mezclados: algo de A con algo de B). Todo debe rechazarse y nada de B debe cambiar.
 * Si se agrega una ruta con id, agrégala a {@link #casos()}.
 */
class AislamientoEmpresasTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired ObjectMapper json;

    long eA, eB, uA, uB, tA, tB, pA, pB, cB, dB, aA, aB, fB, vB, acB;

    long id(String sql, Object... args) {
        return jdbc.queryForObject(sql + " RETURNING id", Long.class, args);
    }

    @BeforeEach
    void datos() {
        long rolAdmin = jdbc.queryForObject("SELECT id FROM rol WHERE nombre='ADMIN_EMPRESA'", Long.class);
        eA = id("INSERT INTO empresa (ruc, razon_social, regimen_laboral) VALUES ('20999000611','EMPRESA A','GENERAL')");
        eB = id("INSERT INTO empresa (ruc, razon_social, regimen_laboral) VALUES ('20999000622','EMPRESA B','GENERAL')");
        uA = id("INSERT INTO usuario (empresa_id, rol_id, nombres, apellidos, email, password) VALUES (?,?,'Ana','A','ana@a.test','x')", eA, rolAdmin);
        uB = id("INSERT INTO usuario (empresa_id, rol_id, nombres, apellidos, email, password) VALUES (?,?,'Beto','B','beto@b.test','x')", eB, rolAdmin);
        String t = "INSERT INTO trabajador (empresa_id, tipo_documento, numero_documento, nombres, apellidos, fecha_ingreso, sueldo_base) VALUES (?, 'DNI', ?, ?, 'Prueba', '2025-01-01', 2000)";
        tA = id(t, eA, "40000611", "TrabA");
        tB = id(t, eB, "40000622", "TrabB");
        // Cumple años hoy: la notificación de cumpleaños tampoco debe mostrarlo a la empresa A.
        jdbc.update("UPDATE trabajador SET fecha_nacimiento = CURRENT_DATE - INTERVAL '30 years' WHERE id = ?", tB);
        String p = "INSERT INTO periodo_planilla (empresa_id, nombre, tipo, fecha_inicio, fecha_fin) VALUES (?, ?, 'MENSUAL', '2027-03-01', '2027-03-31')";
        pA = id(p, eA, "Marzo A");
        pB = id(p, eB, "Marzo B");
        cB = id("INSERT INTO concepto_planilla (empresa_id, codigo, nombre, tipo) VALUES (?, 'BONO_B_PRUEBA', 'Bono secreto B', 'INGRESO')", eB);
        dB = id("INSERT INTO detalle_planilla (periodo_planilla_id, trabajador_id, concepto_planilla_id, tipo, monto) VALUES (?,?,?, 'INGRESO', 777)", pB, tB, cB);
        String a = "INSERT INTO asistencias (empresa_id, trabajador_id, fecha, estado) VALUES (?, ?, '2027-03-02', 'ASISTIO')";
        aA = id(a, eA, tA);
        aB = id(a, eB, tB);
        fB = id("INSERT INTO feriado (empresa_id, fecha, nombre) VALUES (?, '2027-03-15', 'Aniversario B')", eB);
        vB = id("INSERT INTO vacacion (empresa_id, trabajador_id, fecha_inicio, fecha_fin, dias) VALUES (?,?,'2027-02-01','2027-02-05',5)", eB, tB);
        acB = id("INSERT INTO acumulacion_vacaciones (empresa_id, trabajador_id, anio_servicio, fecha_acuerdo) VALUES (?,?,1,'2026-12-01')", eB, tB);
    }

    record Caso(HttpMethod metodo, String url, Object cuerpo) {}

    List<Caso> casos() {
        Map<String, Object> asistencia = new LinkedHashMap<>(Map.of("empresaId", eA, "trabajadorId", tB, "fecha", "2027-03-03", "estado", "ASISTIO"));
        Map<String, Object> asistenciaB = new LinkedHashMap<>(Map.of("empresaId", eB, "trabajadorId", tB, "fecha", "2027-03-03", "estado", "ASISTIO"));
        Map<String, Object> trabajador = new LinkedHashMap<>(Map.of("empresaId", eB, "tipoDocumento", "DNI", "numeroDocumento", "40000699",
                "nombres", "Nuevo", "apellidos", "Intruso", "fechaIngreso", "2025-01-01", "fechaNacimiento", "1990-01-01",
                "sueldoBase", 2000, "sistemaPension", "ONP"));
        Map<String, Object> periodo = Map.of("empresaId", eB, "nombre", "Abril", "tipo", "MENSUAL", "fechaInicio", "2027-04-01", "fechaFin", "2027-04-30");
        Map<String, Object> concepto = Map.of("nombre", "Cambio", "tipo", "INGRESO", "esRemunerativo", true);
        Map<String, Object> empresa = Map.of("ruc", "20999000622", "razonSocial", "HACKEADA", "regimenLaboral", "GENERAL");
        List<Map<String, Object>> dias = new ArrayList<>();
        for (int d = 1; d <= 7; d++) dias.add(Map.of("diaSemana", d, "horasJornada", 8, "minutosRefrigerio", 60));
        Map<String, Object> horario = Map.of("dias", dias);
        Map<String, Object> feriado = Map.of("fecha", "2027-03-20", "nombre", "Falso");
        Map<String, Object> vacacion = Map.of("fechaInicio", "2027-05-03", "fechaFin", "2027-05-07");
        Map<String, Object> acumulacion = Map.of("anioServicio", 2, "fechaAcuerdo", "2026-12-02");
        Map<String, Object> liquidacion = Map.of("fechaCese", "2027-03-31", "motivoCese", "RENUNCIA");
        Map<String, Object> usuario = Map.of("empresaId", eB, "rolId", 3, "nombres", "Intruso", "apellidos", "X", "email", "intruso@x.test", "password", "Tornado7Lucuma9");
        HttpMethod G = HttpMethod.GET, P = HttpMethod.POST, U = HttpMethod.PUT, A = HttpMethod.PATCH, D = HttpMethod.DELETE;
        return List.of(
            new Caso(G, "/api/asistencias/" + aB, null),
            new Caso(U, "/api/asistencias/" + aB, asistenciaB),
            new Caso(D, "/api/asistencias/" + aB, null),
            new Caso(G, "/api/asistencias/empresa/" + eB, null),
            new Caso(G, "/api/asistencias/empresa/" + eB + "/fechas?fechaDesde=2027-03-01&fechaHasta=2027-03-31", null),
            new Caso(P, "/api/asistencias", asistencia),
            new Caso(P, "/api/asistencias", asistenciaB),
            new Caso(U, "/api/asistencias/" + aA, asistencia),
            new Caso(G, "/api/conceptos-planilla/" + cB, null),
            new Caso(U, "/api/conceptos-planilla/" + cB, concepto),
            new Caso(A, "/api/conceptos-planilla/" + cB + "/estado?activo=false", null),
            new Caso(G, "/api/conceptos-planilla/empresa/" + eB, null),
            new Caso(P, "/api/conceptos-planilla/empresa/" + eB, concepto),
            new Caso(G, "/api/conceptos-planilla/codigo/BONO_B_PRUEBA", null),
            new Caso(G, "/api/detalles-planilla/periodo/" + pB, null),
            new Caso(G, "/api/detalles-planilla/periodo/" + pB + "/reporte/excel", null),
            new Caso(G, "/api/detalles-planilla/periodo/" + pB + "/reporte/pdf", null),
            new Caso(G, "/api/detalles-planilla/periodo/" + pB + "/resumen", null),
            new Caso(G, "/api/detalles-planilla/periodo/" + pB + "/trabajador/" + tB, null),
            new Caso(G, "/api/detalles-planilla/periodo/" + pB + "/trabajador/" + tB + "/boleta", null),
            new Caso(G, "/api/detalles-planilla/periodo/" + pB + "/trabajador/" + tB + "/boleta/pdf", null),
            new Caso(G, "/api/detalles-planilla/periodo/" + pB + "/trabajador/" + tB + "/resumen", null),
            new Caso(G, "/api/detalles-planilla/trabajador/" + tB, null),
            new Caso(U, "/api/detalles-planilla/" + dB, Map.of("periodoPlanillaId", pB, "trabajadorId", tB, "conceptoPlanillaId", cB, "monto", 1)),
            new Caso(D, "/api/detalles-planilla/" + dB, null),
            new Caso(P, "/api/detalles-planilla/periodo/" + pB + "/generar", null),
            new Caso(P, "/api/detalles-planilla", Map.of("periodoPlanillaId", pA, "trabajadorId", tB, "conceptoPlanillaId", cB, "monto", 1)),
            new Caso(P, "/api/detalles-planilla", Map.of("periodoPlanillaId", pA, "trabajadorId", tA, "conceptoPlanillaId", cB, "monto", 1)),
            new Caso(G, "/api/empresas/" + eB, null),
            new Caso(U, "/api/empresas/" + eB, empresa),
            new Caso(G, "/api/empresas/" + eB + "/feriados", null),
            new Caso(P, "/api/empresas/" + eB + "/feriados", feriado),
            new Caso(D, "/api/empresas/" + eB + "/feriados/" + fB, null),
            new Caso(D, "/api/empresas/" + eA + "/feriados/" + fB, null),
            new Caso(G, "/api/empresas/" + eB + "/horario", null),
            new Caso(U, "/api/empresas/" + eB + "/horario", horario),
            new Caso(G, "/api/periodos-planilla/empresa/" + eB, null),
            new Caso(G, "/api/periodos-planilla/empresa/" + eB + "/abiertos", null),
            new Caso(G, "/api/periodos-planilla/" + pB, null),
            new Caso(A, "/api/periodos-planilla/" + pB + "/cerrar", null),
            new Caso(P, "/api/periodos-planilla", periodo),
            new Caso(G, "/api/afpnet/periodo/" + pB + "/archivo", null),
            new Caso(G, "/api/afpnet/periodo/" + pB + "/resumen", null),
            new Caso(G, "/api/plame/periodo/" + pB + "/archivo", null),
            new Caso(G, "/api/plame/periodo/" + pB + "/resumen", null),
            new Caso(G, "/api/trabajadores/empresa/" + eB, null),
            new Caso(G, "/api/trabajadores/empresa/" + eB + "/vacaciones/alertas", null),
            new Caso(G, "/api/trabajadores/" + tB, null),
            new Caso(U, "/api/trabajadores/" + tB, trabajador),
            new Caso(A, "/api/trabajadores/" + tB + "/baja?fechaCese=2027-03-31", null),
            new Caso(A, "/api/trabajadores/" + tB + "/reactivar", null),
            new Caso(G, "/api/trabajadores/" + tB + "/planillas-cerradas", null),
            new Caso(G, "/api/trabajadores/" + tB + "/vacaciones", null),
            new Caso(P, "/api/trabajadores/" + tB + "/vacaciones", vacacion),
            new Caso(P, "/api/trabajadores/" + tB + "/vacaciones/acumulaciones", acumulacion),
            new Caso(D, "/api/trabajadores/" + tB + "/vacaciones/" + vB, null),
            new Caso(D, "/api/trabajadores/" + tA + "/vacaciones/" + vB, null),
            new Caso(D, "/api/trabajadores/" + tB + "/vacaciones/acumulaciones/" + acB, null),
            new Caso(D, "/api/trabajadores/" + tA + "/vacaciones/acumulaciones/" + acB, null),
            new Caso(P, "/api/trabajadores/" + tB + "/liquidacion", liquidacion),
            new Caso(P, "/api/trabajadores", trabajador),
            new Caso(G, "/api/usuarios/" + uB, null),
            new Caso(U, "/api/usuarios/" + uB, Map.of("nombres", "X", "apellidos", "Y", "email", "beto@b.test", "rolId", 3)),
            new Caso(A, "/api/usuarios/" + uB + "/estado", Map.of("estado", "INACTIVO")),
            new Caso(U, "/api/usuarios/" + uB + "/password", Map.of("password", "Tornado7Lucuma9")),
            new Caso(P, "/api/usuarios", usuario),
            new Caso(A, "/api/plataforma/empresas/" + eB + "/estado", Map.of("estado", "INACTIVA"))
        );
    }

    /** Pares mezclados (algo propio + algo ajeno): se rechazan como "no pertenece" o "no existe". */
    private static final Map<String, Integer> PARES_MEZCLADOS = Map.of(
            "El trabajador no pertenece a la empresa indicada", 400,
            "El feriado no existe", 400,
            "Concepto de planilla no encontrado", 404,
            "Vacaciones no encontradas", 404,
            "Acuerdo de acumulación no encontrado", 404);

    /** Marcas de la empresa B que nunca deben aparecer en lo que ve A. */
    private static final List<String> MARCAS_B = List.of(
            "TrabB", "40000622", "Bono secreto B", "BONO_B_PRUEBA", "Marzo B", "EMPRESA B", "beto@b.test", "Aniversario B");

    private UsernamePasswordAuthenticationToken comoAdminDeA() {
        Usuario ana = usuarios.findById(uA).orElseThrow();
        return new UsernamePasswordAuthenticationToken(ana, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN_EMPRESA")));
    }

    @Test
    void elAdministradorDeUnaEmpresaNoLeeNiModificaDatosDeOtra() throws Exception {
        var auth = comoAdminDeA();
        var fallas = new ArrayList<String>();
        for (Caso c : casos()) {
            var req = request(c.metodo(), c.url()).with(authentication(auth));
            if (c.cuerpo() != null) {
                req = req.contentType("application/json").content(json.writeValueAsString(c.cuerpo()));
            }
            MvcResult r = mvc.perform(req).andReturn();
            int estado = r.getResponse().getStatus();
            String cuerpo = r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            boolean rechazado = estado == 403 || estado == 404
                    || PARES_MEZCLADOS.entrySet().stream().anyMatch(e -> e.getValue() == estado && cuerpo.contains(e.getKey()));
            // El error repite la ruta pedida ("path"); eso no es un dato de B.
            String sinRuta = cuerpo.replaceAll("\"path\":\"[^\"]*\"", "");
            boolean filtra = MARCAS_B.stream().anyMatch(sinRuta::contains);
            if (!rechazado || filtra) {
                fallas.add(estado + " " + c.metodo() + " " + c.url() + " -> " + cuerpo);
            }
        }
        var zlink = multipart("/api/asistencias/importar-zlink/vista-previa")
                .file(new MockMultipartFile("archivo", "a.xlsx", "application/octet-stream", new byte[] {1}))
                .param("empresaId", String.valueOf(eB)).with(authentication(auth));
        int estadoZlink = mvc.perform(zlink).andReturn().getResponse().getStatus();
        if (estadoZlink != 403) {
            fallas.add(estadoZlink + " importar-zlink con empresaId de B");
        }
        org.assertj.core.api.Assertions.assertThat(fallas).as("rutas que dejaron pasar a la empresa A").isEmpty();

        // Y nada de B cambió.
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForMap(
                "SELECT (SELECT count(*) FROM asistencias WHERE empresa_id = ?) a, (SELECT count(*) FROM detalle_planilla WHERE periodo_planilla_id = ?) d, "
                + "(SELECT count(*) FROM vacacion WHERE empresa_id = ?) v, (SELECT count(*) FROM acumulacion_vacaciones WHERE empresa_id = ?) ac, "
                + "(SELECT count(*) FROM feriado WHERE empresa_id = ?) f, (SELECT count(*) FROM trabajador WHERE empresa_id = ?) t, "
                + "(SELECT count(*) FROM usuario WHERE empresa_id = ?) u, (SELECT estado FROM periodo_planilla WHERE id = ?) pe, "
                + "(SELECT razon_social FROM empresa WHERE id = ?) rs, (SELECT fecha_cese FROM trabajador WHERE id = ?) fc",
                eB, pB, eB, eB, eB, eB, eB, pB, eB, tB))
                .containsEntry("a", 1L).containsEntry("d", 1L).containsEntry("v", 1L).containsEntry("ac", 1L)
                .containsEntry("f", 1L).containsEntry("t", 1L).containsEntry("u", 1L)
                .containsEntry("rs", "EMPRESA B").containsEntry("fc", null);
    }

    /** Un concepto de B responde exactamente igual que uno que no existe: no se puede saber si B lo usa. */
    @Test
    void unConceptoDeOtraEmpresaNoSeDistingueDeUnoInexistente() throws Exception {
        var auth = comoAdminDeA();
        for (String[] par : List.of(
                new String[] {"/api/conceptos-planilla/codigo/BONO_B_PRUEBA", "/api/conceptos-planilla/codigo/NO_EXISTE_NUNCA"},
                new String[] {"/api/conceptos-planilla/" + cB, "/api/conceptos-planilla/999999999"})) {
            MvcResult deB = mvc.perform(request(HttpMethod.GET, par[0]).with(authentication(auth))).andReturn();
            MvcResult inexistente = mvc.perform(request(HttpMethod.GET, par[1]).with(authentication(auth))).andReturn();
            org.assertj.core.api.Assertions.assertThat(deB.getResponse().getStatus()).as(par[0]).isEqualTo(404)
                    .isEqualTo(inexistente.getResponse().getStatus());
            org.assertj.core.api.Assertions.assertThat(mensaje(deB)).as(par[0]).isEqualTo(mensaje(inexistente));
        }
    }

    private String mensaje(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).path("message").asText();
    }

    @Test
    void lasListasDeLaEmpresaActualNoMuestranNadaDeOtra() throws Exception {
        var auth = comoAdminDeA();
        var fallas = new ArrayList<String>();
        for (String url : List.of("/api/trabajadores", "/api/conceptos-planilla", "/api/conceptos-planilla/activos",
                "/api/cumpleanos", "/api/dashboard/planillas", "/api/dashboard/planillas/totales-mensuales",
                "/api/dashboard/planillas/ultimas", "/api/empresas", "/api/periodos-planilla", "/api/usuarios",
                "/api/auditoria-planilla/empresa-actual/pagina", "/api/t-registro/resumen")) {
            MvcResult r = mvc.perform(request(HttpMethod.GET, url).with(authentication(auth))).andReturn();
            String cuerpo = r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            if (MARCAS_B.stream().anyMatch(cuerpo::contains)) {
                fallas.add(r.getResponse().getStatus() + " " + url + " -> " + cuerpo);
            }
        }
        org.assertj.core.api.Assertions.assertThat(fallas).as("listas que muestran datos de la empresa B").isEmpty();
    }
}
