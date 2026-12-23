package com.planillapro.backend.demo;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La demo borra los datos al arrancar: nunca debe hacerlo si hay datos de una empresa real, y nunca
 * debe borrar lo que cargan las migraciones.
 */
@SpringBootTest
@Transactional
class ReinicioDemoTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EmpresaRepository empresas;

    @Test
    void unaEmpresaQueNoEsLaDemoImpideBorrarLaBase() {
        Empresa real = new Empresa();
        real.setRuc("20111222333");
        real.setRazonSocial("EMPRESA REAL S.A.C.");
        real.setRegimenLaboral("GENERAL");
        empresas.saveAndFlush(real);

        assertThat(ReinicioDemo.tieneEmpresasReales(dataSource)).isTrue();
    }

    @Test
    void lasEmpresasCreadasDespuesDeLaDemoNoImpidenElReinicio() {
        // La plataforma y las empresas que crean los visitantes tienen un id mayor que la demo.
        assertThat(ReinicioDemo.hayEmpresasReales(1L, 2L)).isFalse();
        assertThat(ReinicioDemo.hayEmpresasReales(1L, null)).isFalse();
        assertThat(ReinicioDemo.hayEmpresasReales(null, null)).isFalse();
    }

    @Test
    void unaEmpresaAnteriorALaDemoOSinDemoEsReal() {
        // Si alguien arrancó la demo sobre una base real, sus empresas son anteriores a la demo.
        assertThat(ReinicioDemo.hayEmpresasReales(10L, 3L)).isTrue();
        assertThat(ReinicioDemo.hayEmpresasReales(null, 3L)).isTrue();
    }

    @Test
    void elReinicioBorraLasEmpresasYConservaLoDelSistema() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long rolesAntes = contar(jdbc, "SELECT COUNT(*) FROM rol");
        long conceptosSistema = contar(jdbc, "SELECT COUNT(*) FROM concepto_planilla WHERE empresa_id IS NULL");
        long feriadosNacionales = contar(jdbc, "SELECT COUNT(*) FROM feriado WHERE empresa_id IS NULL");
        long parametros = contar(jdbc, "SELECT COUNT(*) FROM parametro_legal");
        assertThat(conceptosSistema).isPositive();
        assertThat(feriadosNacionales).isPositive();

        Empresa empresa = new Empresa();
        empresa.setRuc(DatosDemo.RUC_DEMO);
        empresa.setRazonSocial("DEMO");
        empresa.setRegimenLaboral("GENERAL");
        empresa = empresas.saveAndFlush(empresa);
        jdbc.update("INSERT INTO feriado (empresa_id, fecha, nombre) VALUES (?, DATE '2027-03-15', 'Aniversario')",
                empresa.getId());
        jdbc.update("INSERT INTO concepto_planilla (empresa_id, codigo, nombre, tipo) VALUES (?, 'E_BONO', 'Bono', 'INGRESO')",
                empresa.getId());

        ReinicioDemo.borrarDatos(jdbc);

        assertThat(contar(jdbc, "SELECT COUNT(*) FROM empresa")).isZero();
        assertThat(contar(jdbc, "SELECT nextval(pg_get_serial_sequence('empresa', 'id'))"))
                .as("la demo vuelve a tener los mismos ids").isEqualTo(1L);
        assertThat(contar(jdbc, "SELECT COUNT(*) FROM concepto_planilla WHERE empresa_id IS NOT NULL")).isZero();
        assertThat(contar(jdbc, "SELECT COUNT(*) FROM feriado WHERE empresa_id IS NOT NULL")).isZero();
        assertThat(contar(jdbc, "SELECT COUNT(*) FROM rol")).isEqualTo(rolesAntes);
        assertThat(contar(jdbc, "SELECT COUNT(*) FROM concepto_planilla WHERE empresa_id IS NULL")).isEqualTo(conceptosSistema);
        assertThat(contar(jdbc, "SELECT COUNT(*) FROM feriado WHERE empresa_id IS NULL")).isEqualTo(feriadosNacionales);
        assertThat(contar(jdbc, "SELECT COUNT(*) FROM parametro_legal")).isEqualTo(parametros);
    }

    @Test
    void todaTablaQueDependeDeUnaEmpresaEstaEnElBorrado() {
        // Tablas que apuntan, directa o indirectamente, a empresa. Si una migración agrega otra y no se
        // suma a ReinicioDemo.BORRADOS, el DELETE FROM empresa fallaría y la demo no arrancaría.
        List<String> dependientes = new JdbcTemplate(dataSource).queryForList("""
                WITH RECURSIVE dep(tabla) AS (
                    SELECT 'empresa'::regclass
                    UNION
                    SELECT c.conrelid::regclass FROM pg_constraint c JOIN dep ON c.confrelid = dep.tabla
                    WHERE c.contype = 'f'
                )
                SELECT tabla::text FROM dep
                """, String.class);

        assertThat(dependientes).allSatisfy(tabla -> assertThat(ReinicioDemo.BORRADOS)
                .as("falta borrar %s en ReinicioDemo.BORRADOS", tabla)
                .anyMatch(sql -> sql.startsWith("DELETE FROM " + tabla + " ") || sql.equals("DELETE FROM " + tabla)));
    }

    private static long contar(JdbcTemplate jdbc, String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
