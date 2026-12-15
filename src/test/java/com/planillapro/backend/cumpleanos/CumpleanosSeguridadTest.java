package com.planillapro.backend.cumpleanos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Los cumpleaños solo los ven ADMIN_EMPRESA y RRHH. */
@SpringBootTest
@AutoConfigureMockMvc
class CumpleanosSeguridadTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser(roles = "CONTADOR")
    void contadorNoLosVe() throws Exception {
        mvc.perform(get("/api/cumpleanos")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminNoLosVe() throws Exception {
        mvc.perform(get("/api/cumpleanos")).andExpect(status().isForbidden());
    }

    @Test
    void sinSesionNoLosVe() throws Exception {
        mvc.perform(get("/api/cumpleanos")).andExpect(result ->
                org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isIn(401, 403));
    }
}
