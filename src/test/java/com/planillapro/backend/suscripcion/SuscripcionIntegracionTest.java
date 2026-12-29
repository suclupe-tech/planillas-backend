package com.planillapro.backend.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

/** El corte por falta de pago, contra el servidor completo (filtro JWT real, base de datos real). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SuscripcionIntegracionTest {

    private static final String CLAVE = "Girasol-Rojo-48";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private EmpresaRepository empresas;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private Suscripcion suscripcion;

    private Empresa empresa;
    private String token;

    @BeforeEach
    void empresaConUsuario() throws Exception {
        empresa = new Empresa();
        empresa.setRuc("20999000556");
        empresa.setRazonSocial("MOROSA SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa.setEstado("ACTIVA");
        empresa = empresas.save(empresa);

        Usuario rrhh = new Usuario();
        rrhh.setEmpresa(empresa);
        rrhh.setRol(roles.findByNombre("RRHH").orElseThrow());
        rrhh.setNombres("Ana");
        rrhh.setApellidos("Quispe");
        rrhh.setEmail("ana@morosa.pe");
        rrhh.setPassword(passwordEncoder.encode(CLAVE));
        usuarios.saveAndFlush(rrhh);

        String respuesta = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "ana@morosa.pe", "password", CLAVE))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        token = json.readTree(respuesta).get("token").asText();
    }

    private void pagadoHasta(LocalDate fecha) {
        empresa.setPagadoHasta(fecha);
        empresas.saveAndFlush(empresa);
    }

    private MockHttpServletRequestBuilder con(MockHttpServletRequestBuilder r) {
        return r.header("Authorization", "Bearer " + token);
    }

    private MockHttpServletRequestBuilder nuevoPeriodo() throws Exception {
        return con(post("/api/periodos-planilla").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("empresaId", empresa.getId(), "nombre", "Enero 2027",
                        "tipo", "MENSUAL", "fechaInicio", "2027-01-01", "fechaFin", "2027-01-31"))));
    }

    @Test
    void vencidaPasadaLaGraciaSoloPuedeConsultar() throws Exception {
        pagadoHasta(suscripcion.hoy().minusDays(10));

        mvc.perform(con(get("/api/suscripcion")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("SOLO_LECTURA"))
                .andExpect(jsonPath("$.mensaje").isNotEmpty());
        mvc.perform(con(get("/api/trabajadores"))).andExpect(status().isOk());
        mvc.perform(con(get("/api/periodos-planilla/empresa/" + empresa.getId()))).andExpect(status().isOk());

        mvc.perform(nuevoPeriodo())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("SUSCRIPCION_VENCIDA"));
        assertThat(empresas.findById(empresa.getId())).isPresent();

        // Cambiar su propia contraseña sigue permitido: es seguridad, no uso del servicio.
        mvc.perform(con(put("/api/cuenta/password")).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("passwordActual", CLAVE,
                                "passwordNueva", "Otra-Clave-Segura-93"))))
                .andExpect(status().isOk());
    }

    @Test
    void enLaGraciaYAlDiaTrabajaNormalConAviso() throws Exception {
        pagadoHasta(suscripcion.hoy().minusDays(2));
        mvc.perform(con(get("/api/suscripcion"))).andExpect(jsonPath("$.estado").value("EN_GRACIA"));
        mvc.perform(nuevoPeriodo()).andExpect(status().isCreated());

        pagadoHasta(suscripcion.hoy().plusDays(3));
        mvc.perform(con(get("/api/suscripcion")))
                .andExpect(jsonPath("$.estado").value("POR_VENCER"))
                .andExpect(jsonPath("$.diasRestantes").value(3));
    }

    @Test
    void alRenovarElPagoVuelveAPoderRegistrarSinVolverAEntrar() throws Exception {
        pagadoHasta(suscripcion.hoy().minusDays(30));
        mvc.perform(nuevoPeriodo()).andExpect(status().isForbidden());

        pagadoHasta(suscripcion.hoy().plusDays(30));
        mvc.perform(con(get("/api/suscripcion")))
                .andExpect(jsonPath("$.estado").value("AL_DIA"))
                .andExpect(jsonPath("$.mensaje").doesNotExist());
        mvc.perform(nuevoPeriodo()).andExpect(status().isCreated());
    }

    @Test
    void sinFechaDePagoNoHayCorte() throws Exception {
        mvc.perform(con(get("/api/suscripcion"))).andExpect(jsonPath("$.estado").value("SIN_CONTROL"));
        mvc.perform(nuevoPeriodo()).andExpect(status().isCreated());
    }
}
