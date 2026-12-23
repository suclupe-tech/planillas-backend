package com.planillapro.backend.cuenta;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Frena a quien prueba contraseñas actuales por fuerza bruta con una sesión robada:
 * tras 5 fallos en 15 minutos, ese usuario queda bloqueado para cambiar su contraseña 15 minutos.
 * Vive en memoria: con varias instancias del backend cada una cuenta por separado.
 */
@Component
public class LimiteIntentos {

    static final int MAXIMO = 5;
    static final Duration VENTANA = Duration.ofMinutes(15);

    private final Map<Long, Deque<Instant>> fallos = new ConcurrentHashMap<>();
    private final Clock reloj;

    public LimiteIntentos() {
        this(Clock.systemUTC());
    }

    LimiteIntentos(Clock reloj) {
        this.reloj = reloj;
    }

    public boolean bloqueado(Long usuarioId) {
        Deque<Instant> lista = fallos.get(usuarioId);
        if (lista == null) {
            return false;
        }
        synchronized (lista) {
            limpiar(lista);
            return lista.size() >= MAXIMO;
        }
    }

    public void registrarFallo(Long usuarioId) {
        Deque<Instant> lista = fallos.computeIfAbsent(usuarioId, id -> new ArrayDeque<>());
        synchronized (lista) {
            limpiar(lista);
            lista.addLast(reloj.instant());
        }
    }

    public void limpiar(Long usuarioId) {
        fallos.remove(usuarioId);
    }

    private void limpiar(Deque<Instant> lista) {
        Instant limite = reloj.instant().minus(VENTANA);
        while (!lista.isEmpty() && lista.peekFirst().isBefore(limite)) {
            lista.removeFirst();
        }
    }
}
