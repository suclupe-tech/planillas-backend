package com.planillapro.backend.usuario.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Contraseña nueva que el administrador asigna a un usuario (por ejemplo, si la olvidó). */
public record PasswordUsuarioDTO(
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 10, max = 72, message = "La contraseña debe tener entre 10 y 72 caracteres")
        String password
) {
}
