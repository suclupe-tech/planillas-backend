package com.planillapro.backend.suscripcion;

import java.time.format.DateTimeFormatter;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.planillapro.backend.correo.Correo;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.suscripcion.Suscripcion.Estado;
import com.planillapro.backend.suscripcion.dto.EstadoSuscripcionDTO;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

/**
 * Avisa por correo a los administradores de cada empresa cuando su suscripción está por vencer,
 * venció (días de gracia) o pasó a solo lectura. Cada aviso sale una sola vez por fecha "pagado hasta":
 * si se renueva el pago, el ciclo empieza de nuevo con la nueva fecha.
 *
 * Revisa cada hora mientras el servidor está despierto. En el plan gratuito de Render el servidor
 * se duerme sin uso; por eso se avisa según el estado actual (si se durmió el día exacto, el aviso
 * sale en la siguiente revisión, no se pierde).
 */
@Service
public class AvisoPorCorreo {

    private static final Logger log = LoggerFactory.getLogger(AvisoPorCorreo.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final Suscripcion suscripcion;
    private final Correo correo;
    private final JdbcTemplate jdbc;
    private final List<String> rucsProtegidos;

    public AvisoPorCorreo(EmpresaRepository empresas, UsuarioRepository usuarios, Suscripcion suscripcion,
                          Correo correo, JdbcTemplate jdbc,
                          @Value("${app.plataforma.rucs-protegidos:}") List<String> rucsProtegidos) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.suscripcion = suscripcion;
        this.correo = correo;
        this.jdbc = jdbc;
        this.rucsProtegidos = rucsProtegidos;
    }

    @Scheduled(initialDelayString = "${app.correo.primera-revision:PT2M}", fixedDelayString = "${app.correo.cada:PT1H}")
    public void revisarProgramado() {
        if (!correo.activo()) {
            return;
        }
        try {
            int enviados = revisar();
            if (enviados > 0) {
                log.info("Avisos de suscripción enviados: {}", enviados);
            }
        } catch (RuntimeException e) {
            log.warn("No se pudo revisar los avisos de suscripción: {}", e.getMessage());
        }
    }

    /** Envía los avisos pendientes. Devuelve cuántos correos salieron. */
    public int revisar() {
        if (!correo.activo()) {
            return 0;
        }
        int enviados = 0;
        for (Empresa empresa : empresas.findAll()) {
            if (empresa.getPagadoHasta() == null || !"ACTIVA".equals(empresa.getEstado())
                    || rucsProtegidos.contains(empresa.getRuc())) {
                continue;
            }
            Estado estado = suscripcion.estado(empresa.getPagadoHasta());
            if (estado != Estado.POR_VENCER && estado != Estado.EN_GRACIA && estado != Estado.SOLO_LECTURA) {
                continue;
            }
            enviados += avisar(empresa, estado);
        }
        return enviados;
    }

    private int avisar(Empresa empresa, Estado estado) {
        List<Usuario> admins = usuarios.findByEmpresaIdAndRolNombreAndEstado(empresa.getId(), "ADMIN_EMPRESA", "ACTIVO");
        if (admins.isEmpty()) {
            return 0;
        }
        // Se reserva el aviso antes de enviar: dos revisiones a la vez no lo mandan dos veces.
        int reservado = jdbc.update("INSERT INTO aviso_suscripcion (empresa_id, tipo, pagado_hasta) VALUES (?, ?, ?)"
                + " ON CONFLICT DO NOTHING", empresa.getId(), estado.name(), empresa.getPagadoHasta());
        if (reservado == 0) {
            return 0;
        }
        EstadoSuscripcionDTO resumen = suscripcion.resumen(empresa.getPagadoHasta());
        String asunto = asunto(empresa, estado);
        int enviados = 0;
        for (Usuario admin : admins) {
            try {
                correo.enviar(admin.getEmail(), admin.getNombres() + " " + admin.getApellidos(), asunto,
                        texto(admin, empresa, resumen));
                enviados++;
            } catch (RuntimeException e) {
                log.warn("No se pudo enviar el aviso {} de la empresa {}: {}", estado, empresa.getId(), e.getMessage());
            }
        }
        if (enviados == 0) {
            // Nadie lo recibió: se libera para reintentar en la siguiente revisión.
            jdbc.update("DELETE FROM aviso_suscripcion WHERE empresa_id = ? AND tipo = ? AND pagado_hasta = ?",
                    empresa.getId(), estado.name(), empresa.getPagadoHasta());
        }
        return enviados;
    }

    static String asunto(Empresa empresa, Estado estado) {
        String vence = empresa.getPagadoHasta().format(FECHA);
        return switch (estado) {
            case POR_VENCER -> "PlanillaPro: tu suscripción vence el " + vence;
            case EN_GRACIA -> "PlanillaPro: tu suscripción venció el " + vence;
            default -> "PlanillaPro: la cuenta de " + empresa.getRazonSocial() + " está en solo lectura";
        };
    }

    static String texto(Usuario admin, Empresa empresa, EstadoSuscripcionDTO resumen) {
        return "Hola " + admin.getNombres() + ",\n\n"
                + "Te escribimos por la suscripción de " + empresa.getRazonSocial() + " (RUC " + empresa.getRuc()
                + ") a PlanillaPro.\n\n"
                + resumen.mensaje() + "\n\n"
                + "Para renovar, responde a este correo o comunícate con nosotros. Si ya realizaste el pago,"
                + " no tienes que hacer nada: se registrará en tu cuenta.\n\n"
                + "Equipo de PlanillaPro\n";
    }
}
