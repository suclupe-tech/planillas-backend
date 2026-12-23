package com.planillapro.backend.rol;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Solo existen los roles que tienen permisos definidos (LECTURA se quitó en V39). */
@SpringBootTest
@Transactional
class RolesDelSistemaTest {

    @Autowired private RolRepository roles;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void soloExistenLosRolesConPermisos() {
        assertThat(roles.findAll()).extracting(Rol::getNombre)
                .containsExactlyInAnyOrder("SUPER_ADMIN", "ADMIN_EMPRESA", "RRHH", "CONTADOR");
    }

    @Test
    void laMigracionSeDetieneSiAlguienTieneElRol() throws Exception {
        // Reproduce la base antes de V39 con un usuario LECTURA y ejecuta la misma comprobación.
        jdbc.update("INSERT INTO rol (nombre, descripcion) VALUES ('LECTURA', 'prueba')");
        Long empresa = jdbc.queryForObject("INSERT INTO empresa (ruc, razon_social, regimen_laboral) "
                + "VALUES ('20999000555', 'PRUEBA V39', 'GENERAL') RETURNING id", Long.class);
        jdbc.update("INSERT INTO usuario (empresa_id, rol_id, nombres, apellidos, email, password) "
                + "SELECT ?, id, 'Lector', 'Prueba', 'lector@v39.test', 'x' FROM rol WHERE nombre = 'LECTURA'", empresa);

        String sql;
        try (var in = getClass().getResourceAsStream("/db/migration/V39__quitar_rol_lectura.sql")) {
            sql = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.execute(sql))
                .hasMessageContaining("Hay usuarios con el rol LECTURA");
    }
}
