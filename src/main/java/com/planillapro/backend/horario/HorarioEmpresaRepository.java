package com.planillapro.backend.horario;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HorarioEmpresaRepository extends JpaRepository<HorarioEmpresa, Long> {

    /** Todas las versiones del horario, de la más antigua a la más nueva. */
    List<HorarioEmpresa> findByEmpresaIdOrderByVigenteDesdeAscDiaSemanaAsc(Long empresaId);

    /** El día de la versión que rige en una fecha: la más reciente que empezó en o antes de esa fecha. */
    Optional<HorarioEmpresa> findFirstByEmpresaIdAndDiaSemanaAndVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(
            Long empresaId, Short diaSemana, LocalDate fecha);

    boolean existsByEmpresaIdAndVigenteDesde(Long empresaId, LocalDate vigenteDesde);

    void deleteByEmpresaIdAndVigenteDesde(Long empresaId, LocalDate vigenteDesde);
}
