package com.planillapro.backend.liquidacion;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LiquidacionCeseRepository extends JpaRepository<LiquidacionCese, Long> {

    Optional<LiquidacionCese> findByPeriodoPlanillaId(Long periodoPlanillaId);
}
