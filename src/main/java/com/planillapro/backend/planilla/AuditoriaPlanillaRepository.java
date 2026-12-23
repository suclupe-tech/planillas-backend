package com.planillapro.backend.planilla;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.usuario.Usuario;

import java.util.List;

public interface AuditoriaPlanillaRepository extends JpaRepository<AuditoriaPlanilla, Long>,
        JpaSpecificationExecutor<AuditoriaPlanilla> {

    // Trae usuario, periodo y trabajador en la misma consulta (evita una consulta por fila).
    @Override
    @EntityGraph(attributePaths = {"usuario", "empresa", "periodoPlanilla", "trabajador", "detallePlanilla"})
    Page<AuditoriaPlanilla> findAll(Specification<AuditoriaPlanilla> spec, Pageable pageable);

    List<AuditoriaPlanilla> findByPeriodoPlanillaIdOrderByFechaHoraDesc(Long periodoPlanillaId);

    List<AuditoriaPlanilla> findByTrabajadorIdOrderByFechaHoraDesc(Long trabajadorId);

    List<AuditoriaPlanilla> findTop200ByEmpresaIdOrderByFechaHoraDesc(Long empresaId);

    List<AuditoriaPlanilla> findByUsuarioIdOrderByFechaHoraDesc(Long usuarioId);

    List<AuditoriaPlanilla> findByEmpresaIdAndAccionOrderByFechaHoraDesc(
            Long empresaId,
            String accion
    );

    List<AuditoriaPlanilla> findByPeriodoPlanillaIdAndAccionOrderByFechaHoraDesc(
            Long periodoPlanillaId,
            String accion
    );

    @Query("select a.accion, count(a) from AuditoriaPlanilla a where a.empresa.id = :empresaId group by a.accion")
    List<Object[]> contarPorAccion(@Param("empresaId") Long empresaId);

    @Query("select distinct a.usuario from AuditoriaPlanilla a where a.empresa.id = :empresaId")
    List<Usuario> usuariosConRegistros(@Param("empresaId") Long empresaId);

    @Query("select distinct a.periodoPlanilla from AuditoriaPlanilla a where a.empresa.id = :empresaId")
    List<PeriodoPlanilla> periodosConRegistros(@Param("empresaId") Long empresaId);
}
