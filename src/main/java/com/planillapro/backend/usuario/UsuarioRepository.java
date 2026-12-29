package com.planillapro.backend.usuario;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> findByIdForUpdate(@Param("id") Long id);

    List<Usuario> findByEmpresaId(Long empresaId);

    long countByEmpresaId(Long empresaId);

    long countByEmpresaIdAndRolNombreAndEstadoAndIdNot(Long empresaId, String rolNombre, String estado, Long id);

    Optional<Usuario> findFirstByEmpresaIdAndRolNombreOrderByIdAsc(Long empresaId, String rolNombre);

    List<Usuario> findByEmpresaIdAndRolNombreAndEstado(Long empresaId, String rolNombre, String estado);
}