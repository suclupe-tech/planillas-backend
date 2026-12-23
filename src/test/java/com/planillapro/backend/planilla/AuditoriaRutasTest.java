package com.planillapro.backend.planilla;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Las rutas antiguas de la auditoría buscaban por id de periodo, trabajador o usuario sin comprobar la
 * empresa: con un id ajeno se leía la auditoría de otra empresa. Se quitaron; solo quedan las de
 * /empresa-actual, que siempre filtran por la empresa del usuario.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuditoriaRutasTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser(roles = "ADMIN_EMPRESA")
    void lasRutasSinFiltroDeEmpresaYaNoExisten() throws Exception {
        for (String ruta : new String[] {
                "/api/auditoria-planilla/periodo/1",
                "/api/auditoria-planilla/periodo/1/accion/GENERAR_PLANILLA",
                "/api/auditoria-planilla/trabajador/1",
                "/api/auditoria-planilla/usuario/1",
                "/api/auditoria-planilla/accion/CREAR_USUARIO",
                "/api/auditoria-planilla/empresa-actual"}) {
            mvc.perform(get(ruta)).andExpect(status().isNotFound());
        }
    }
}
