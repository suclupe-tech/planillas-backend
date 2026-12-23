package com.planillapro.backend.usuario;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    List<Usuario> findByEmpresaId(Long empresaId);

    long countByEmpresaId(Long empresaId);

    long countByEmpresaIdAndRolNombreAndEstadoAndIdNot(Long empresaId, String rolNombre, String estado, Long id);

    Optional<Usuario> findFirstByEmpresaIdAndRolNombreOrderByIdAsc(Long empresaId, String rolNombre);
}