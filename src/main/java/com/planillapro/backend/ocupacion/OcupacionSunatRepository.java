package com.planillapro.backend.ocupacion;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OcupacionSunatRepository extends JpaRepository<OcupacionSunat, String> {

    @Query("""
            select o from OcupacionSunat o
            where (lower(o.nombre) like lower(concat('%', :texto, '%')) or o.codigo like concat(:texto, '%'))
              and (:categoria = '' or (:categoria = 'EJECUTIVO' and o.ejecutivo = true)
                   or (:categoria = 'EMPLEADO' and o.empleado = true)
                   or (:categoria = 'OBRERO' and o.obrero = true))
            order by o.nombre
            """)
    List<OcupacionSunat> buscar(@Param("texto") String texto, @Param("categoria") String categoria, Pageable pageable);
}
