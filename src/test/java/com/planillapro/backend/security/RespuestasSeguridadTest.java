package com.planillapro.backend.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.security.jwt.JwtService;
import com.planillapro.backend.usuario.UsuarioRepository;

/** 401 sin sesión válida, 403 sin permiso del rol, 404 si la ruta no existe. Con JWT real. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RespuestasSeguridadTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private JwtService jwt;

    private String tokenRrhh;

    @BeforeEach
    void datos() {
        Long empresa = jdbc.queryForObject("INSERT INTO empresa (ruc, razon_social, regimen_laboral) "
                + "VALUES ('20999000688', 'RUTAS SAC', 'GENERAL') RETURNING id", Long.class);
        Long usuario = jdbc.queryForObject("INSERT INTO usuario (empresa_id, rol_id, nombres, apellidos, email, password) "
                + "SELECT ?, id, 'Rita', 'Rutas', 'rita@rutas.test', 'x' FROM rol WHERE nombre = 'RRHH' RETURNING id",
                Long.class, empresa);
        tokenRrhh = "Bearer " + jwt.generarToken(usuarios.findById(usuario).orElseThrow());
    }

    @Test
    void sinTokenEs401ConMensaje() throws Exception {
        mvc.perform(get("/api/trabajadores"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Tu sesión expiró o no es válida. Vuelve a iniciar sesión"));
    }

    @Test
    void tokenInvalidoEs401() throws Exception {
        mvc.perform(get("/api/trabajadores").header("Authorization", "Bearer no.es.un.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rolSinPermisoEs403ConMensaje() throws Exception {
        mvc.perform(get("/api/usuarios").header("Authorization", tokenRrhh))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Tu rol no tiene permiso para esta acción"));
    }

    @Test
    void rutaInexistenteConSesionEs404() throws Exception {
        mvc.perform(get("/api/no-existe").header("Authorization", tokenRrhh))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("La ruta no existe"));
    }

    @Test
    void rutaInexistenteSinSesionEs401() throws Exception {
        // Sin sesión no se revela qué rutas existen.
        mvc.perform(get("/api/no-existe")).andExpect(status().isUnauthorized());
    }

    @Test
    void laRutaPermitidaSigueFuncionando() throws Exception {
        mvc.perform(get("/api/trabajadores").header("Authorization", tokenRrhh)).andExpect(status().isOk());
    }
}
