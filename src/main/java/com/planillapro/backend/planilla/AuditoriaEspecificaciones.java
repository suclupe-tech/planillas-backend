package com.planillapro.backend.planilla;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.planillapro.backend.planilla.dto.FiltroAuditoria;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.usuario.Usuario;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Traduce los filtros de la pantalla de auditoría a una consulta (siempre dentro de una empresa). */
final class AuditoriaEspecificaciones {

    private static final String CON_TILDE = "áéíóúüñ";
    private static final String SIN_TILDE = "aeiouun";

    private AuditoriaEspecificaciones() {
    }

    static Specification<AuditoriaPlanilla> de(Long empresaId, FiltroAuditoria filtro) {
        return (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            condiciones.add(cb.equal(root.get("empresa").get("id"), empresaId));

            if (hayTexto(filtro.categoria())) {
                if (!CategoriaAuditoria.existe(filtro.categoria())) {
                    throw new BusinessException("Categoría de auditoría no válida: " + filtro.categoria());
                }
                condiciones.add(root.get("accion").in(CategoriaAuditoria.acciones(filtro.categoria())));
            }
            if (filtro.usuarioId() != null) {
                condiciones.add(cb.equal(root.get("usuario").get("id"), filtro.usuarioId()));
            }
            if (filtro.periodoId() != null) {
                condiciones.add(cb.equal(root.get("periodoPlanilla").get("id"), filtro.periodoId()));
            }
            if (filtro.desde() != null) {
                condiciones.add(cb.greaterThanOrEqualTo(root.get("fechaHora"), filtro.desde().atStartOfDay()));
            }
            if (filtro.hasta() != null) {
                condiciones.add(cb.lessThan(root.get("fechaHora"), filtro.hasta().plusDays(1).atStartOfDay()));
            }
            if (hayTexto(filtro.q())) {
                // Busca en la descripción, el trabajador (nombre o documento) y quien hizo la acción, sin tildes.
                Join<AuditoriaPlanilla, Trabajador> trabajador = root.join("trabajador", JoinType.LEFT);
                Join<AuditoriaPlanilla, Usuario> usuario = root.join("usuario", JoinType.INNER);
                String patron = "%" + normalizar(filtro.q()) + "%";
                condiciones.add(cb.or(
                        cb.like(sinTildes(cb, root.get("descripcion")), patron),
                        cb.like(sinTildes(cb, cb.concat(cb.concat(trabajador.get("nombres"), " "), trabajador.get("apellidos"))), patron),
                        cb.like(trabajador.get("numeroDocumento"), patron),
                        cb.like(sinTildes(cb, cb.concat(cb.concat(usuario.get("nombres"), " "), usuario.get("apellidos"))), patron)
                ));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
    }

    private static Expression<String> sinTildes(CriteriaBuilder cb, Expression<String> texto) {
        return cb.function("translate", String.class, cb.lower(texto), cb.literal(CON_TILDE), cb.literal(SIN_TILDE));
    }

    static String normalizar(String texto) {
        String minusculas = texto.trim().toLowerCase();
        StringBuilder resultado = new StringBuilder(minusculas.length());
        for (char c : minusculas.toCharArray()) {
            int i = CON_TILDE.indexOf(c);
            char limpio = i >= 0 ? SIN_TILDE.charAt(i) : c;
            // % y _ son comodines de LIKE: se buscan como texto normal.
            if (limpio != '%' && limpio != '_' && limpio != '\\') {
                resultado.append(limpio);
            }
        }
        return resultado.toString();
    }

    private static boolean hayTexto(String valor) {
        return valor != null && !valor.isBlank();
    }
}
