package com.planillapro.backend.cuenta.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Los límites de tamaño solo cortan entradas absurdas antes de llegar a BCrypt;
 * las reglas reales de la contraseña nueva están en PoliticaPassword.
 */
public record CambiarPasswordDTO(
        @NotBlank(message = "Ingresa tu contraseña actual")
        @Size(max = 200, message = "La contraseña actual no es válida")
        String passwordActual,

        @NotBlank(message = "Ingresa la contraseña nueva")
        @Size(max = 200, message = "La contraseña nueva es demasiado larga")
        String passwordNueva
) {
    // Que una excepción o un log nunca impriman las contraseñas.
    @Override
    public String toString() {
        return "CambiarPasswordDTO[***]";
    }
}
