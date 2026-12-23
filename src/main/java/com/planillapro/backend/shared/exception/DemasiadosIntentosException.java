package com.planillapro.backend.shared.exception;

/** 429: se superó el límite de intentos. Lleva los segundos de espera para la cabecera Retry-After. */
public class DemasiadosIntentosException extends RuntimeException {

    private final long segundos;

    public DemasiadosIntentosException(long segundos) {
        super("Demasiados intentos fallidos. Espera " + Math.max(1, (segundos + 59) / 60)
                + " min y vuelve a intentarlo");
        this.segundos = segundos;
    }

    public long getSegundos() {
        return segundos;
    }
}
