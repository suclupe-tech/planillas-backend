package com.planillapro.backend.concepto;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ConceptoPlanillaRepository extends JpaRepository<ConceptoPlanilla, Long> {

    Optional<ConceptoPlanilla> findByCodigo(String codigo);

    boolean existsByCodigo(String codigo);

    List<ConceptoPlanilla> findByTipo(String tipo);

    List<ConceptoPlanilla> findByEstado(String estado);

    List<ConceptoPlanilla> findByEmpresaIdIsNull();

    List<ConceptoPlanilla> findByEmpresaIdIsNullAndEstado(String estado);

    List<ConceptoPlanilla> findByEmpresaIdIsNullAndTipo(String tipo);

    /** Conceptos del sistema + los de la empresa. */
    List<ConceptoPlanilla> findByEmpresaIdIsNullOrEmpresaIdOrderByIdAsc(Long empresaId);

    /** La planilla cerrada más reciente que usa el concepto, si hay alguna. */
    @Query(value = """
            SELECT p.nombre
              FROM detalle_planilla d
              JOIN periodo_planilla p ON p.id = d.periodo_planilla_id
             WHERE d.concepto_planilla_id = :conceptoId AND p.estado = 'CERRADO'
             ORDER BY p.fecha_fin DESC
             LIMIT 1
            """, nativeQuery = true)
    Optional<String> planillaCerradaQueLoUsa(Long conceptoId);
}
