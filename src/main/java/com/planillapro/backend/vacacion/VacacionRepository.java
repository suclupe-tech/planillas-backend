package com.planillapro.backend.vacacion;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface VacacionRepository extends JpaRepository<Vacacion, Long> {

    List<Vacacion> findByTrabajadorIdOrderByFechaInicioAsc(Long trabajadorId);

    List<Vacacion> findByEmpresaId(Long empresaId);

    /** Vacaciones que se cruzan con el rango [desde, hasta]. */
    List<Vacacion> findByTrabajadorIdAndFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(
            Long trabajadorId, LocalDate hasta, LocalDate desde);
}
