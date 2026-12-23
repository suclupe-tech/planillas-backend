package com.planillapro.backend.cuenta.dto;

/** Token nuevo: los anteriores (otros dispositivos) dejan de servir tras el cambio. */
public record PasswordCambiadaDTO(String token, String tipoToken, String mensaje) {
}
