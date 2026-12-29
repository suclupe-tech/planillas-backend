package com.planillapro.backend.correo;

public class CorreoException extends RuntimeException {
    public CorreoException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
