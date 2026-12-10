package com.planillapro.backend.ocupacion;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Búsqueda en la Tabla 30 de SUNAT (para el formulario del trabajador). */
@RestController
@RequestMapping("/api/ocupaciones")
public class OcupacionSunatController {

    private final OcupacionSunatRepository repository;

    public OcupacionSunatController(OcupacionSunatRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<Map<String, String>> buscar(@RequestParam(defaultValue = "") String q,
                                            @RequestParam(defaultValue = "") String categoria) {
        String texto = q.trim();
        if (texto.length() < 2) {
            return List.of();
        }
        return repository.buscar(texto, categoria.trim().toUpperCase(), PageRequest.of(0, 20)).stream()
                .map(o -> Map.of("codigo", o.getCodigo(), "nombre", o.getNombre()))
                .toList();
    }
}
