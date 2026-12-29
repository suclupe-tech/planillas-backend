package com.planillapro.backend.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.correo.Correo;
import com.planillapro.backend.correo.CorreoException;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

/** Los avisos por correo contra la base real, con un proveedor de correo de mentira. */
@SpringBootTest
@Transactional
class AvisoPorCorreoIntegracionTest {

    record Enviado(String para, String asunto, String texto) { }

    static class CorreoDePrueba implements Correo {
        final List<Enviado> enviados = new ArrayList<>();
        boolean falla;

        @Override
        public void enviar(String para, String nombre, String asunto, String texto) {
            if (falla) {
                throw new CorreoException("proveedor caído", null);
            }
            enviados.add(new Enviado(para, asunto, texto));
        }

        @Override
        public boolean activo() {
            return true;
        }
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        CorreoDePrueba correoDePrueba() {
            return new CorreoDePrueba();
        }
    }

    @Autowired private AvisoPorCorreo avisos;
    @Autowired private CorreoDePrueba correo;
    @Autowired private Suscripcion suscripcion;
    @Autowired private EmpresaRepository empresas;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;

    private Empresa empresa;

    @BeforeEach
    void empresaConAdministradores() {
        correo.enviados.clear();
        correo.falla = false;
        empresa = new Empresa();
        empresa.setRuc("20999000557");
        empresa.setRazonSocial("AVISADA SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa.setEstado("ACTIVA");
        empresa = empresas.save(empresa);
        usuario("ana@avisada.pe", "ADMIN_EMPRESA", "ACTIVO");
        usuario("ex@avisada.pe", "ADMIN_EMPRESA", "INACTIVO");
        usuario("rrhh@avisada.pe", "RRHH", "ACTIVO");
    }

    private void usuario(String email, String rol, String estado) {
        Usuario u = new Usuario();
        u.setEmpresa(empresa);
        u.setRol(roles.findByNombre(rol).orElseThrow());
        u.setNombres("Ana");
        u.setApellidos("Quispe");
        u.setEmail(email);
        u.setPassword("x");
        u.setEstado(estado);
        usuarios.save(u);
    }

    private void pagadoHasta(LocalDate fecha) {
        empresa.setPagadoHasta(fecha);
        empresas.saveAndFlush(empresa);
    }

    private List<Enviado> deEstaEmpresa() {
        return correo.enviados.stream().filter(e -> e.para().endsWith("@avisada.pe")).toList();
    }

    @Test
    void cadaAvisoSaleUnaSolaVezYSoloALosAdministradoresActivos() {
        pagadoHasta(suscripcion.hoy().plusDays(3));
        avisos.revisar();
        avisos.revisar();

        assertThat(deEstaEmpresa()).extracting(Enviado::para).containsExactly("ana@avisada.pe");
        assertThat(deEstaEmpresa().get(0).asunto()).contains("vence el");
        assertThat(deEstaEmpresa().get(0).texto()).contains("AVISADA SAC").contains("Hola Ana");
    }

    @Test
    void elCicloAvanzaConElEstadoYEmpiezaDeNuevoAlRenovar() {
        pagadoHasta(suscripcion.hoy().plusDays(3));
        avisos.revisar();
        pagadoHasta(suscripcion.hoy().minusDays(10));
        avisos.revisar();
        assertThat(deEstaEmpresa()).hasSize(2);
        assertThat(deEstaEmpresa().get(1).asunto()).contains("solo lectura");

        pagadoHasta(suscripcion.hoy().plusDays(30));
        avisos.revisar();
        assertThat(deEstaEmpresa()).as("al día: no se avisa").hasSize(2);

        pagadoHasta(suscripcion.hoy().plusDays(2));
        avisos.revisar();
        assertThat(deEstaEmpresa()).as("nueva fecha: nuevo aviso").hasSize(3);
    }

    @Test
    void siElProveedorFallaSeReintentaEnLaSiguienteRevision() {
        pagadoHasta(suscripcion.hoy().minusDays(1));
        correo.falla = true;
        avisos.revisar();
        assertThat(deEstaEmpresa()).isEmpty();

        correo.falla = false;
        avisos.revisar();
        assertThat(deEstaEmpresa()).hasSize(1);
        assertThat(deEstaEmpresa().get(0).asunto()).contains("venció");
    }

    @Test
    void noSeAvisaAEmpresasAlDiaSinControlOSuspendidas() {
        avisos.revisar();   // sin fecha
        pagadoHasta(suscripcion.hoy().plusDays(20));
        avisos.revisar();   // al día
        empresa.setEstado("SUSPENDIDA");
        pagadoHasta(suscripcion.hoy().minusDays(20));
        avisos.revisar();   // suspendida
        assertThat(deEstaEmpresa()).isEmpty();
    }
}
