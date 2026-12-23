package com.planillapro.backend.security.limite;

import jakarta.servlet.http.HttpServletRequest;

/**
 * IP real del cliente detrás del proxy de Render (que usa Cloudflare).
 * <ol>
 *   <li>{@code CF-Connecting-IP}: lo escribe Cloudflare y reemplaza cualquier valor que envíe el cliente.</li>
 *   <li>Primer valor de {@code X-Forwarded-For}.</li>
 *   <li>La dirección de la conexión.</li>
 * </ol>
 * Si el backend se expusiera sin proxy, estas cabeceras serían falsificables; en ese caso el límite por IP
 * se puede eludir, pero el límite por cuenta sigue funcionando.
 */
public final class IpCliente {

    private static final int LARGO_MAXIMO = 64;

    private IpCliente() {
    }

    public static String de(HttpServletRequest request) {
        String cloudflare = limpiar(request.getHeader("CF-Connecting-IP"));
        if (cloudflare != null) {
            return cloudflare;
        }
        String reenviada = request.getHeader("X-Forwarded-For");
        if (reenviada != null) {
            String primera = limpiar(reenviada.split(",")[0]);
            if (primera != null) {
                return primera;
            }
        }
        return request.getRemoteAddr();
    }

    /** Solo caracteres de una IPv4/IPv6: evita claves enormes o texto raro en los logs. */
    private static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String v = valor.trim();
        if (v.isEmpty() || v.length() > LARGO_MAXIMO || !v.matches("[0-9A-Fa-f:.]+")) {
            return null;
        }
        return v;
    }
}
