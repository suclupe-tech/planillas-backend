package com.planillapro.backend.horario;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface FeriadoRepository extends JpaRepository<Feriado, Long> {

    /** Feriados nacionales y de la empresa entre dos fechas. */
    @Query("""
            SELECT f FROM Feriado f
            WHERE (f.empresaId IS NULL OR f.empresaId = :empresaId)
              AND f.fecha BETWEEN :desde AND :hasta
            ORDER BY f.fecha, f.empresaId NULLS FIRST
            """)
    List<Feriado> deEmpresaEntre(@Param("empresaId") Long empresaId,
                                 @Param("desde") LocalDate desde,
                                 @Param("hasta") LocalDate hasta);

    @Query("""
            SELECT COUNT(f) > 0 FROM Feriado f
            WHERE (f.empresaId IS NULL OR f.empresaId = :empresaId) AND f.fecha = :fecha
            """)
    boolean esFeriado(@Param("empresaId") Long empresaId, @Param("fecha") LocalDate fecha);
}
