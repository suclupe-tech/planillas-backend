package com.planillapro.backend.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sin el perfil demo, la ruta de credenciales no debe existir. */
@SpringBootTest
@AutoConfigureMockMvc
class AccesoDemoControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void sinPerfilDemoNoEntregaCredenciales() throws Exception {
        mvc.perform(get("/api/demo/acceso")).andExpect(status().isNotFound());
    }
}
