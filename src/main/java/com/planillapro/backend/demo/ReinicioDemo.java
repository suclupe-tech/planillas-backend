package com.planillapro.backend.demo;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * En la demo, cada arranque vacía la base y la vuelve a crear; luego {@link DatosDemo} carga los
 * datos ficticios. En el plan gratuito de Render el servidor se apaga tras 15 minutos sin uso, así
 * que quien entre después de una pausa siempre encuentra la demo limpia, aunque alguien la haya cambiado.
 *
 * Protección: si la base tiene alguna empresa que no es la demo, no borra nada.
 */
@Configuration
@Profile("demo")
public class ReinicioDemo {

    private static final Logger log = LoggerFactory.getLogger(ReinicioDemo.class);

    @Bean
    FlywayMigrationStrategy reiniciarDemo(@Value("${app.demo.reiniciar:true}") boolean reiniciar) {
        return flyway -> {
            if (!reiniciar) {
                log.info("Reinicio de la demo desactivado (DEMO_REINICIAR=false)");
            } else if (tieneEmpresasReales(flyway.getConfiguration().getDataSource())) {
                log.warn("La base tiene empresas que no son la demo: no se borra nada");
            } else {
                flyway.clean();
                log.info("Base de la demo vaciada para cargar los datos de nuevo");
            }
            flyway.migrate();
        };
    }

    static boolean tieneEmpresasReales(DataSource dataSource) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Boolean existe = jdbc.queryForObject("SELECT to_regclass('empresa') IS NOT NULL", Boolean.class);
        if (!Boolean.TRUE.equals(existe)) {
            return false;
        }
        Integer otras = jdbc.queryForObject(
                "SELECT COUNT(*) FROM empresa WHERE ruc <> ?", Integer.class, DatosDemo.RUC_DEMO);
        return otras != null && otras > 0;
    }
}
