package com.planillapro.backend.demo;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * El servidor responde unos segundos antes de que DatosDemo termine de guardar los datos.
 * ApplicationReadyEvent llega después de todos los runners, con su transacción ya confirmada:
 * desde ahí el login de la demo funciona.
 */
@Component
@Profile("demo")
public class EstadoDemo {

    private volatile boolean lista;

    @EventListener(ApplicationReadyEvent.class)
    public void marcarLista() {
        lista = true;
    }

    public boolean estaLista() {
        return lista;
    }
}
