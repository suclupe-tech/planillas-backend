package com.planillapro.backend.horario;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HorarioEmpresaRepository extends JpaRepository<HorarioEmpresa, Long> {

    List<HorarioEmpresa> findByEmpresaIdOrderByDiaSemana(Long empresaId);

    Optional<HorarioEmpresa> findByEmpresaIdAndDiaSemana(Long empresaId, Short diaSemana);

    void deleteByEmpresaId(Long empresaId);
}
