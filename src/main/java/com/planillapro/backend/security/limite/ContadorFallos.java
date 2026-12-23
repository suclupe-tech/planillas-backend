package com.planillapro.backend.security.limite;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cuenta fallos por clave en una ventana deslizante. Con {@code maximo} fallos dentro de la ventana
 * la clave queda bloqueada hasta que el más antiguo de ellos salga de la ventana.
 *
 * <p>Vive en memoria y tiene un tope de claves para que nadie pueda agotar la RAM inventando claves
 * (emails o IPs falsas). Al llegar al tope se descartan primero las claves sin fallos vigentes.
 */
public class ContadorFallos<K> {

    private final int maximo;
    private final Duration ventana;
    private final int maximoClaves;
    private final Clock reloj;
    private final Map<K, Deque<Instant>> fallos = new ConcurrentHashMap<>();

    public ContadorFallos(int maximo, Duration ventana, int maximoClaves, Clock reloj) {
        this.maximo = maximo;
        this.ventana = ventana;
        this.maximoClaves = maximoClaves;
        this.reloj = reloj;
    }

    /** Segundos que faltan para poder volver a intentar; 0 si la clave no está bloqueada. */
    public long segundosDeBloqueo(K clave) {
        Deque<Instant> lista = fallos.get(clave);
        if (lista == null) {
            return 0;
        }
        synchronized (lista) {
            descartarVencidos(lista);
            if (lista.size() < maximo) {
                return 0;
            }
            // Se libera cuando salen de la ventana los fallos que sobran por encima del máximo - 1.
            Iterator<Instant> it = lista.iterator();
            Instant liberador = it.next();
            for (int i = 0; i < lista.size() - maximo; i++) {
                liberador = it.next();
            }
            long segundos = Duration.between(reloj.instant(), liberador.plus(ventana)).toSeconds();
            return Math.max(1, segundos + 1);
        }
    }

    public boolean bloqueado(K clave) {
        return segundosDeBloqueo(clave) > 0;
    }

    public void registrarFallo(K clave) {
        if (!fallos.containsKey(clave) && fallos.size() >= maximoClaves) {
            depurar();
        }
        Deque<Instant> lista = fallos.computeIfAbsent(clave, c -> new ArrayDeque<>());
        synchronized (lista) {
            descartarVencidos(lista);
            lista.addLast(reloj.instant());
            // No hace falta guardar más fallos que los necesarios para decidir el bloqueo.
            while (lista.size() > maximo * 2) {
                lista.removeFirst();
            }
        }
    }

    public void limpiar(K clave) {
        fallos.remove(clave);
    }

    int claves() {
        return fallos.size();
    }

    private void depurar() {
        fallos.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                descartarVencidos(e.getValue());
                return e.getValue().isEmpty();
            }
        });
        if (fallos.size() >= maximoClaves) {
            // Sigue lleno de fallos vigentes: se libera espacio quitando las claves con menos fallos.
            fallos.entrySet().removeIf(e -> e.getValue().size() < maximo);
        }
    }

    private void descartarVencidos(Deque<Instant> lista) {
        Instant limite = reloj.instant().minus(ventana);
        while (!lista.isEmpty() && !lista.peekFirst().isAfter(limite)) {
            lista.removeFirst();
        }
    }
}
