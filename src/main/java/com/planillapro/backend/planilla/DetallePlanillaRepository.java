package com.planillapro.backend.planilla;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.planillapro.backend.periodo.PeriodoPlanilla;

public interface DetallePlanillaRepository extends JpaRepository<DetallePlanilla, Long> {

    List<DetallePlanilla> findByPeriodoPlanillaId(Long periodoPlanillaId);

    List<DetallePlanilla> findByTrabajadorId(Long trabajadorId);

    /** Planillas cerradas en las que aparece el trabajador (ya se le pagaron con sus datos de ese momento). */
    @Query("select distinct d.periodoPlanilla from DetallePlanilla d "
            + "where d.trabajador.id = :trabajadorId and d.periodoPlanilla.estado = 'CERRADO'")
    List<PeriodoPlanilla> periodosCerradosDelTrabajador(@Param("trabajadorId") Long trabajadorId);

    List<DetallePlanilla> findByPeriodoPlanillaIdAndTrabajadorId(
            Long periodoPlanillaId,
            Long trabajadorId
    );

    Optional<DetallePlanilla> findByPeriodoPlanillaIdAndTrabajadorIdAndConceptoPlanillaId(
            Long periodoPlanillaId,
            Long trabajadorId,
            Long conceptoPlanillaId
    );

    boolean existsByPeriodoPlanillaIdAndTrabajadorIdAndConceptoPlanillaId(
            Long periodoPlanillaId,
            Long trabajadorId,
            Long conceptoPlanillaId
    );
}