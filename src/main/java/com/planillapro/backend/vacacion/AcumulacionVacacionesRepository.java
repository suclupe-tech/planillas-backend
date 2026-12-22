package com.planillapro.backend.vacacion;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AcumulacionVacacionesRepository extends JpaRepository<AcumulacionVacaciones, Long> {

    List<AcumulacionVacaciones> findByTrabajadorIdOrderByAnioServicioAsc(Long trabajadorId);

    List<AcumulacionVacaciones> findByEmpresaId(Long empresaId);

    /** Años de servicio con acuerdo de acumulación del trabajador. */
    default List<Integer> aniosDe(Long trabajadorId) {
        return findByTrabajadorIdOrderByAnioServicioAsc(trabajadorId).stream()
                .map(AcumulacionVacaciones::getAnioServicio)
                .toList();
    }
}
