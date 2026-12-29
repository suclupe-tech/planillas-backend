package com.planillapro.backend.correo;

/** Envío de correos de la plataforma (texto plano). */
public interface Correo {

    /** Lanza CorreoException si el proveedor no lo aceptó. */
    void enviar(String para, String nombre, String asunto, String texto);

    /** false si no hay proveedor configurado: los avisos no se envían ni se marcan como enviados. */
    boolean activo();
}
