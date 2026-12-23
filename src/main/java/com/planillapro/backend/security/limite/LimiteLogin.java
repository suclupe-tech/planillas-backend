package com.planillapro.backend.security.limite;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.planillapro.backend.usuario.Usuario;

/**
 * Frena la fuerza bruta contra el login con dos contadores en memoria:
 * <ul>
 *   <li><b>Por cuenta</b>: 10 fallos en 15 minutos bloquean ese email desde cualquier IP. Los emails que no
 *       existen cuentan igual, así el bloqueo no revela qué cuentas están registradas.</li>
 *   <li><b>Por IP</b>: 30 fallos en 15 minutos bloquean esa IP para cualquier email (frena a quien prueba
 *       una contraseña común contra muchas cuentas).</li>
 * </ul>
 * Las cuentas públicas de la demo no se bloquean por cuenta: su contraseña es pública, así que el bloqueo
 * no protege nada y permitiría que cualquiera deje la demo inutilizable para los demás.
 */
@Component
public class LimiteLogin {

    static final int MAXIMO_POR_CUENTA = 10;
    static final int MAXIMO_POR_IP = 30;
    static final Duration VENTANA = Duration.ofMinutes(15);
    private static final int MAXIMO_CLAVES = 50_000;

    private static final Logger log = LoggerFactory.getLogger(LimiteLogin.class);

    private final ContadorFallos<String> porCuenta;
    private final ContadorFallos<String> porIp;
    private final Set<String> cuentasPublicas;

    @Autowired
    public LimiteLogin(@Value("${app.usuarios.protegidos:}") List<String> cuentasPublicas) {
        this(cuentasPublicas, Clock.systemUTC());
    }

    LimiteLogin(List<String> cuentasPublicas, Clock reloj) {
        this.porCuenta = new ContadorFallos<>(MAXIMO_POR_CUENTA, VENTANA, MAXIMO_CLAVES, reloj);
        this.porIp = new ContadorFallos<>(MAXIMO_POR_IP, VENTANA, MAXIMO_CLAVES, reloj);
        this.cuentasPublicas = cuentasPublicas.stream()
                .filter(e -> e != null && !e.isBlank())
                .map(Usuario::normalizarEmail)
                .collect(Collectors.toSet());
    }

    /** Segundos que debe esperar este intento; 0 si puede intentar. */
    public long segundosDeEspera(String ip, String email) {
        long cuenta = esPublica(email) ? 0 : porCuenta.segundosDeBloqueo(email);
        return Math.max(cuenta, porIp.segundosDeBloqueo(ip));
    }

    public void registrarFallo(String ip, String email) {
        if (!esPublica(email)) {
            porCuenta.registrarFallo(email);
            if (porCuenta.bloqueado(email)) {
                log.warn("Login bloqueado por intentos fallidos para una cuenta (último intento desde {})", ip);
            }
        }
        porIp.registrarFallo(ip);
        if (porIp.bloqueado(ip)) {
            log.warn("Login bloqueado por intentos fallidos desde la IP {}", ip);
        }
    }

    /**
     * Un ingreso correcto limpia el contador de la cuenta, no el de la IP: si no, un atacante con una cuenta
     * propia podría reiniciar su contador de IP entrando con ella entre intento e intento.
     */
    public void registrarExito(String email) {
        porCuenta.limpiar(email);
    }

    private boolean esPublica(String email) {
        return cuentasPublicas.contains(email);
    }
}
