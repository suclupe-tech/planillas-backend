package com.planillapro.backend.security;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.planillapro.backend.shared.exception.ApiErrorResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Respuestas JSON de la capa de seguridad, con el mismo formato que el resto de errores:
 * <ul>
 *   <li>401: no hay sesión válida (sin token, token vencido o invalidado, usuario o empresa desactivados).</li>
 *   <li>403: hay sesión, pero el rol no tiene permiso para esa ruta.</li>
 * </ul>
 * Antes ambos casos respondían 403 sin cuerpo, y el frontend mostraba "sin permiso" cuando en realidad
 * la sesión había vencido.
 */
@Component
public class RespuestasSeguridad implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper json;

    public RespuestasSeguridad(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException exception) throws IOException {
        escribir(response, request, HttpStatus.UNAUTHORIZED,
                "Tu sesión expiró o no es válida. Vuelve a iniciar sesión");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException exception) throws IOException {
        escribir(response, request, HttpStatus.FORBIDDEN, "Tu rol no tiene permiso para esta acción");
    }

    private void escribir(HttpServletResponse response, HttpServletRequest request, HttpStatus estado,
                          String mensaje) throws IOException {
        response.setStatus(estado.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getOutputStream(),
                new ApiErrorResponse(estado.value(), estado.getReasonPhrase(), mensaje, request.getRequestURI()));
    }
}
