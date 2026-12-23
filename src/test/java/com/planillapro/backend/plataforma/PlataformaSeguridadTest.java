package com.planillapro.backend.plataforma;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El panel de empresas clientes es solo del operador del SaaS. */
@SpringBootTest
@AutoConfigureMockMvc
class PlataformaSeguridadTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser(roles = "ADMIN_EMPRESA")
    void elAdministradorDeUnaEmpresaNoVeLasDemas() throws Exception {
        mvc.perform(get("/api/plataforma/empresas")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void elSuperAdminPasaLaSeguridad() throws Exception {
        // El cuerpo vacío lo rechaza la validación (400), no el rol (403).
        mvc.perform(post("/api/plataforma/empresas").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }
}
