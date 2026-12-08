package com.planillapro.backend.parametro;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ParametroLegalRepository extends JpaRepository<ParametroLegal, Long> {

    // El valor vigente a una fecha es el de la fila más reciente que empezó en o antes de esa fecha.
    Optional<ParametroLegal> findFirstByCodigoAndVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(
            String codigo,
            LocalDate fecha
    );

    List<ParametroLegal> findAllByOrderByCodigoAscVigenteDesdeDesc();

    boolean existsByCodigoAndVigenteDesde(String codigo, LocalDate vigenteDesde);
}
