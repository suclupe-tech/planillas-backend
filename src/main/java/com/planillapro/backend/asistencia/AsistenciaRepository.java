package com.planillapro.backend.asistencia;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AsistenciaRepository extends JpaRepository<Asistencia, Long> {

    List<Asistencia> findByEmpresaIdOrderByFechaDesc(Long empresaId);

    List<Asistencia> findByEmpresaIdAndFechaBetweenOrderByFechaDesc(
            Long empresaId,
            LocalDate fechaDesde,
            LocalDate fechaHasta
    );

    List<Asistencia> findByTrabajadorIdAndFechaBetweenOrderByFechaDesc(
            Long trabajadorId,
            LocalDate fechaDesde,
            LocalDate fechaHasta
    );

    boolean existsByTrabajadorIdAndFecha(Long trabajadorId, LocalDate fecha);

    boolean existsByTrabajadorIdAndFechaAndIdNot(Long trabajadorId, LocalDate fecha, Long id);

    java.util.Optional<Asistencia> findByTrabajadorIdAndFecha(Long trabajadorId, LocalDate fecha);

    /** Asistencias del trabajador que usan esa fecha como su día libre a cambio. */
    List<Asistencia> findByTrabajadorIdAndFechaDescansoSustitutorio(Long trabajadorId, LocalDate fecha);

    List<Asistencia> findByEmpresaIdAndFechaDescansoSustitutorio(Long empresaId, LocalDate fecha);

    List<Asistencia> findByEmpresaIdAndFechaDescansoSustitutorioGreaterThanEqualOrderByFechaDescansoSustitutorio(
            Long empresaId, LocalDate desde);
}