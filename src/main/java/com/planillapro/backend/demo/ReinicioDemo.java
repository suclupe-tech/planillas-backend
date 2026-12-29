package com.planillapro.backend.demo;

import java.util.List;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * En la demo, cada arranque borra los datos y {@link DatosDemo} los vuelve a cargar. En el plan gratuito
 * de Render el servidor se apaga tras 15 minutos sin uso, así que quien entre después de una pausa
 * siempre encuentra la demo limpia, aunque alguien la haya cambiado.
 *
 * El borrado y la carga van en UNA transacción, sin vaciar el esquema. Al desplegar, Render deja la
 * versión anterior atendiendo hasta que la nueva arranca, y las dos usan la misma base: con el
 * esquema vaciado, la anterior respondía 401 o 500 durante cerca de un minuto. Ahora la anterior
 * sigue viendo los datos viejos hasta el commit y luego los nuevos, sin un momento vacío.
 *
 * Solo se borran los datos de las empresas. Lo que cargan las migraciones (roles, conceptos y
 * feriados del sistema, parámetros legales, ocupaciones) se queda: la demo no deja modificarlo.
 *
 * Protección: si la base tiene una empresa creada antes que la de la demo (o no tiene la demo y sí
 * otras empresas), no borra nada: es una base real. Las empresas que se crean después de la demo
 * (la plataforma y las que dan de alta los visitantes desde el panel) se borran con el reinicio.
 */
public final class ReinicioDemo {

    /**
     * En orden: primero lo que apunta a otras tablas. Si una migración agrega una tabla que apunta a
     * empresa (o a algo de esta lista), hay que sumarla aquí: ReinicioDemoTest lo comprueba.
     */
    static final List<String> BORRADOS = List.of(
            "DELETE FROM auditoria_planilla",
            "DELETE FROM liquidacion_cese",
            "DELETE FROM detalle_planilla",
            "DELETE FROM vacacion",
            "DELETE FROM acumulacion_vacaciones",
            "DELETE FROM asistencias",
            "DELETE FROM periodo_planilla",
            "DELETE FROM horario_empresa",
            "DELETE FROM aviso_suscripcion",
            "DELETE FROM usuario",
            "DELETE FROM trabajador",
            "DELETE FROM concepto_planilla WHERE empresa_id IS NOT NULL",
            "DELETE FROM feriado WHERE empresa_id IS NOT NULL",
            "DELETE FROM empresa");

    private ReinicioDemo() {
    }

    /**
     * Borra los datos de todas las empresas y reinicia los ids de las tablas que quedan vacías, para que
     * la demo vuelva a tener los mismos ids (el navegador de un visitante guarda el de su empresa).
     * Debe correr dentro de la transacción que recarga la demo: si algo falla, todo se deshace, también
     * el reinicio de los contadores (ALTER SEQUENCE es transaccional en PostgreSQL; setval no lo es).
     */
    static void borrarDatos(JdbcTemplate jdbc) {
        BORRADOS.forEach(jdbc::update);
        for (String sql : BORRADOS) {
            if (sql.contains(" WHERE ")) {
                continue; // quedan filas del sistema: su contador sigue
            }
            String tabla = sql.substring("DELETE FROM ".length());
            String secuencia = jdbc.queryForObject("SELECT pg_get_serial_sequence(?, 'id')", String.class, tabla);
            if (secuencia != null) {
                jdbc.execute("ALTER SEQUENCE " + secuencia + " RESTART");
            }
        }
    }

    static boolean tieneEmpresasReales(DataSource dataSource) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Boolean existe = jdbc.queryForObject("SELECT to_regclass('empresa') IS NOT NULL", Boolean.class);
        if (!Boolean.TRUE.equals(existe)) {
            return false;
        }
        Long idDemo = jdbc.queryForObject(
                "SELECT MIN(id) FROM empresa WHERE ruc = ?", Long.class, DatosDemo.RUC_DEMO);
        Long idPrimeraOtra = jdbc.queryForObject(
                "SELECT MIN(id) FROM empresa WHERE ruc <> ?", Long.class, DatosDemo.RUC_DEMO);
        return hayEmpresasReales(idDemo, idPrimeraOtra);
    }

    /** Hay datos reales si existe otra empresa y la demo no existe o es posterior a ella. */
    static boolean hayEmpresasReales(Long idDemo, Long idPrimeraOtra) {
        return idPrimeraOtra != null && (idDemo == null || idPrimeraOtra < idDemo);
    }
}
