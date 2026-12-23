package com.planillapro.backend.usuario;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Solo el administrador de la empresa (o el operador) gestiona usuarios. */
@SpringBootTest
@AutoConfigureMockMvc
class UsuarioSeguridadTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser(roles = "RRHH")
    void rrhhNoVeLosUsuarios() throws Exception {
        mvc.perform(get("/api/usuarios")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void contadorNoDesactivaUsuarios() throws Exception {
        mvc.perform(patch("/api/usuarios/1/estado").contentType("application/json").content("{\"estado\":\"INACTIVO\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN_EMPRESA")
    void adminEmpresaPasaLaSeguridad() throws Exception {
        // Contraseña corta: la rechaza la validación (400), no el rol (403).
        mvc.perform(put("/api/usuarios/1/password").contentType("application/json").content("{\"password\":\"corta\"}"))
                .andExpect(status().isBadRequest());
    }
}
