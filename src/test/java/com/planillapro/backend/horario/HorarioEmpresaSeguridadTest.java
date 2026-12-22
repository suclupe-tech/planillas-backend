package com.planillapro.backend.horario;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El horario se configura en "Mi empresa": solo ADMIN_EMPRESA (y SUPER_ADMIN). */
@SpringBootTest
@AutoConfigureMockMvc
class HorarioEmpresaSeguridadTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser(roles = "CONTADOR")
    void contadorNoLoVe() throws Exception {
        mvc.perform(get("/api/empresas/1/horario")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "RRHH")
    void rrhhNoLoCambia() throws Exception {
        mvc.perform(put("/api/empresas/1/horario").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN_EMPRESA")
    void adminEmpresaPuedeAgregarFeriados() throws Exception {
        // Pasa la seguridad: el cuerpo vacío lo rechaza la validación (400), no el rol (403).
        mvc.perform(post("/api/empresas/1/feriados").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "RRHH")
    void rrhhNoAgregaFeriados() throws Exception {
        mvc.perform(post("/api/empresas/1/feriados").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }
}
