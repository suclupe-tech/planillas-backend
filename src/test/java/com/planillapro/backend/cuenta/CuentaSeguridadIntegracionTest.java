package com.planillapro.backend.cuenta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

/**
 * Intenta romper el cambio de contraseña y el login como lo haría un atacante o un cliente con errores,
 * contra el servidor completo (filtro JWT real, base de datos real).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CuentaSeguridadIntegracionTest {

    private static final String CLAVE_INICIAL = "Inicial-Asignada-77";
    private static final String CLAVE_NUEVA = "Girasol-Rojo-48";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private EmpresaRepository empresas;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private javax.sql.DataSource dataSource;

    private Usuario rocio;

    @BeforeEach
    void usuarioConClaveAsignada() {
        Empresa empresa = new Empresa();
        empresa.setRuc("20999000555");
        empresa.setRazonSocial("SEGURA SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa.setEstado("ACTIVA");
        empresa = empresas.save(empresa);

        rocio = new Usuario();
        rocio.setEmpresa(empresa);
        rocio.setRol(roles.findByNombre("RRHH").orElseThrow());
        rocio.setNombres("Rocío");
        rocio.setApellidos("Ramos");
        rocio.setEmail("Rocio.Ramos@Segura.pe ");   // se guarda normalizado
        rocio.setPassword(passwordEncoder.encode(CLAVE_INICIAL));
        rocio.setDebeCambiarPassword(true);
        rocio = usuarios.saveAndFlush(rocio);
    }

    @Test
    void flujoCompletoCambioObligatorioYCierreDeSesiones() throws Exception {
        assertThat(rocio.getEmail()).isEqualTo("rocio.ramos@segura.pe");

        // El login acepta el email con otras mayúsculas y avisa que debe cambiar la contraseña.
        JsonNode login = login("ROCIO.RAMOS@segura.pe", CLAVE_INICIAL);
        assertThat(login.get("debeCambiarPassword").asBoolean()).isTrue();
        String tokenViejo = login.get("token").asText();

        // Con la contraseña asignada no puede usar nada más que el cambio de contraseña.
        mvc.perform(con(get("/api/roles"), tokenViejo))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("DEBE_CAMBIAR_PASSWORD"));

        Thread.sleep(1100);   // los JWT tienen precisión de segundos
        JsonNode cambio = cambiar(tokenViejo, CLAVE_INICIAL, CLAVE_NUEVA, 200);
        String tokenNuevo = cambio.get("token").asText();

        mvc.perform(con(get("/api/roles"), tokenNuevo)).andExpect(status().isOk());
        // El token anterior (otro dispositivo, o robado) ya no sirve.
        mvc.perform(con(get("/api/roles"), tokenViejo)).andExpect(status().isUnauthorized());
        // La contraseña asignada ya no entra; la nueva sí, y sin pedir otro cambio.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("email", "rocio.ramos@segura.pe", "password", CLAVE_INICIAL)))
                .andExpect(status().isUnauthorized());
        assertThat(login("rocio.ramos@segura.pe", CLAVE_NUEVA).get("debeCambiarPassword").asBoolean()).isFalse();

        Integer auditados = jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_planilla WHERE accion = 'CAMBIAR_MI_PASSWORD' AND usuario_id = ?",
                Integer.class, rocio.getId());
        assertThat(auditados).isEqualTo(1);
        Integer conClave = jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_planilla WHERE descripcion LIKE ?", Integer.class, "%" + CLAVE_NUEVA + "%");
        assertThat(conClave).as("la contraseña nunca se guarda en la auditoría").isZero();
    }

    @Test
    void sinTokenNoSePuedeCambiar() throws Exception {
        mvc.perform(put("/api/cuenta/password").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("passwordActual", CLAVE_INICIAL, "passwordNueva", CLAVE_NUEVA)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void entradasMalFormadasDevuelven4xxNunca500() throws Exception {
        String token = login("rocio.ramos@segura.pe", CLAVE_INICIAL).get("token").asText();

        mvc.perform(con(put("/api/cuenta/password"), token).contentType(MediaType.APPLICATION_JSON).content("{malo"))
                .andExpect(status().isBadRequest());
        mvc.perform(con(put("/api/cuenta/password"), token).contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
        mvc.perform(con(put("/api/cuenta/password"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":null,\"passwordNueva\":123}"))
                .andExpect(status().isBadRequest());
        mvc.perform(con(put("/api/cuenta/password"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":[\"x\"],\"passwordNueva\":{\"a\":1}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(con(put("/api/cuenta/password"), token).contentType(MediaType.TEXT_PLAIN).content("hola"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(con(put("/api/cuenta/password"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("passwordActual", CLAVE_INICIAL, "passwordNueva", "x".repeat(5000))))
                .andExpect(status().isBadRequest());

        // Login: contraseña enorme o de más de 72 bytes = credenciales incorrectas, no error interno.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("email", "rocio.ramos@segura.pe", "password", "ñ".repeat(50))))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("email", "rocio.ramos@segura.pe", "password", "x".repeat(10_000))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void parametrosConTipoIncorrectoDevuelven400() throws Exception {
        Thread.sleep(1100);
        String token = cambiar(login("rocio.ramos@segura.pe", CLAVE_INICIAL).get("token").asText(),
                CLAVE_INICIAL, CLAVE_NUEVA, 200).get("token").asText();

        mvc.perform(con(get("/api/auditoria-planilla/empresa-actual/pagina").param("pagina", "abc"), token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El valor de 'pagina' no es válido"));
        mvc.perform(con(get("/api/auditoria-planilla/empresa-actual/pagina").param("desde", "31-12-2026"), token))
                .andExpect(status().isBadRequest());
        // Texto con forma de inyección SQL: se busca como texto, sin error.
        mvc.perform(con(get("/api/auditoria-planilla/empresa-actual/pagina").param("q", "' OR 1=1; DROP TABLE usuario; --"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(0));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario", Integer.class)).isPositive();
    }

    @Test
    void laBaseDeDatosRechazaDatosQueSeSaltenLaAplicacion() {
        Long empresaId = rocio.getEmpresa().getId();
        Long rolId = rocio.getRol().getId();
        String insertar = "INSERT INTO usuario (empresa_id, rol_id, nombres, apellidos, email, password, estado, created_at)"
                + " VALUES (?, ?, ?, ?, ?, 'x', ?, now())";

        // Cada intento en su propio savepoint: en Postgres un error aborta la transacción completa.
        java.sql.Connection conexion = DataSourceUtils.getConnection(dataSource);
        java.util.function.Consumer<Object[]> rechazado = valores -> {
            try {
                java.sql.Savepoint punto = conexion.setSavepoint();
                assertThatThrownBy(() -> jdbc.update(insertar, valores))
                        .isInstanceOf(DataIntegrityViolationException.class);
                conexion.rollback(punto);
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException(e);
            }
        };

        rechazado.accept(new Object[] {empresaId, rolId, "Otra", "Persona", "ROCIO.RAMOS@segura.pe", "ACTIVO"});  // mayúsculas
        rechazado.accept(new Object[] {empresaId, rolId, "Otra", "Persona", "rocio.ramos@segura.pe", "ACTIVO"});  // duplicado
        rechazado.accept(new Object[] {empresaId, rolId, "Otra", "Persona", " nueva@segura.pe", "ACTIVO"});      // espacios
        rechazado.accept(new Object[] {empresaId, rolId, "Otra", "Persona", "", "ACTIVO"});                      // vacío
        rechazado.accept(new Object[] {empresaId, rolId, "Otra", "Persona", "nueva@segura.pe", "BORRADO"});      // estado
        rechazado.accept(new Object[] {empresaId, rolId, "  ", "Persona", "nueva@segura.pe", "ACTIVO"});         // nombre

        // Un dato correcto sí entra (las restricciones no bloquean lo válido).
        assertThat(jdbc.update(insertar, empresaId, rolId, "Otra", "Persona", "nueva@segura.pe", "ACTIVO")).isEqualTo(1);
    }

    @Test
    void elRestablecimientoDelAdministradorCierraLaSesionDelUsuario() throws Exception {
        Thread.sleep(1100);
        String tokenRocio = cambiar(login("rocio.ramos@segura.pe", CLAVE_INICIAL).get("token").asText(),
                CLAVE_INICIAL, CLAVE_NUEVA, 200).get("token").asText();
        mvc.perform(con(get("/api/roles"), tokenRocio)).andExpect(status().isOk());

        Thread.sleep(1100);
        Usuario admin = new Usuario();
        admin.setEmpresa(rocio.getEmpresa());
        admin.setRol(roles.findByNombre("ADMIN_EMPRESA").orElseThrow());
        admin.setNombres("Jefa");
        admin.setApellidos("Admin");
        admin.setEmail("jefa@segura.pe");
        admin.setPassword(passwordEncoder.encode("Clave-De-Jefa-2026"));
        admin = usuarios.saveAndFlush(admin);
        String tokenAdmin = login("jefa@segura.pe", "Clave-De-Jefa-2026").get("token").asText();

        mvc.perform(con(put("/api/usuarios/" + rocio.getId() + "/password"), tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo("password", "Temporal-Nueva-55")))
                .andExpect(status().isOk());

        mvc.perform(con(get("/api/roles"), tokenRocio)).andExpect(status().isUnauthorized());
        assertThat(login("rocio.ramos@segura.pe", "Temporal-Nueva-55").get("debeCambiarPassword").asBoolean()).isTrue();
    }

    @Test
    // El contador vive en memoria del contexto: se descarta para no bloquear a las demás pruebas.
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void elLoginSeBloqueaTrasDiezFallosAunqueLuegoLaContrasenaSeaCorrecta() throws Exception {
        String ip = "192.0.2.77";
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/login").header("CF-Connecting-IP", ip).contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo("email", "rocio.ramos@segura.pe", "password", "Adivinando-" + i)))
                    .andExpect(status().isUnauthorized());
        }
        // Con la contraseña correcta, desde otra IP: sigue bloqueada y no revela si acertó.
        mvc.perform(post("/api/auth/login").header("CF-Connecting-IP", "192.0.2.78").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("email", "ROCIO.RAMOS@segura.pe", "password", CLAVE_INICIAL)))
                .andExpect(status().isTooManyRequests())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().exists("Retry-After"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("Demasiados intentos fallidos")));
        // Un email que no existe se comporta igual: el bloqueo no revela qué cuentas existen.
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/login").header("CF-Connecting-IP", "192.0.2.79").contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo("email", "nadie@segura.pe", "password", "Adivinando-" + i)))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").header("CF-Connecting-IP", "192.0.2.80").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("email", "nadie@segura.pe", "password", "Cualquiera-1")))
                .andExpect(status().isTooManyRequests());
    }

    // ---------- ayudas ----------

    private JsonNode login(String email, String password) throws Exception {
        String respuesta = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("email", email, "password", password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(respuesta);
    }

    private JsonNode cambiar(String token, String actual, String nueva, int estado) throws Exception {
        String respuesta = mvc.perform(con(put("/api/cuenta/password"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("passwordActual", actual, "passwordNueva", nueva)))
                .andExpect(status().is(estado))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return json.readTree(respuesta);
    }

    private static MockHttpServletRequestBuilder con(MockHttpServletRequestBuilder peticion, String token) {
        return peticion.header("Authorization", "Bearer " + token);
    }

    private String cuerpo(String... claveValor) throws Exception {
        var mapa = new java.util.LinkedHashMap<String, String>();
        for (int i = 0; i < claveValor.length; i += 2) {
            mapa.put(claveValor[i], claveValor[i + 1]);
        }
        return json.writeValueAsString(mapa);
    }
}
