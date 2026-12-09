package com.planillapro.backend.concepto;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.planillapro.backend.concepto.dto.ConceptoPlanillaRequestDTO;
import jakarta.validation.Valid;

import com.planillapro.backend.concepto.dto.ConceptoPlanillaResponseDTO;

import java.util.List;

@RestController
@RequestMapping("/api/conceptos-planilla")
public class ConceptoPlanillaController {

    private final ConceptoPlanillaService conceptoPlanillaService;

    public ConceptoPlanillaController(ConceptoPlanillaService conceptoPlanillaService) {
        this.conceptoPlanillaService = conceptoPlanillaService;
    }

    @GetMapping
    public List<ConceptoPlanillaResponseDTO> listar() {
        return conceptoPlanillaService.listar();
    }

    @GetMapping("/activos")
    public List<ConceptoPlanillaResponseDTO> listarActivos() {
        return conceptoPlanillaService.listarActivos();
    }

    @GetMapping("/tipo/{tipo}")
    public List<ConceptoPlanillaResponseDTO> listarPorTipo(@PathVariable String tipo) {
        return conceptoPlanillaService.listarPorTipo(tipo);
    }

    @GetMapping("/{id}")
    public ConceptoPlanillaResponseDTO buscarPorId(@PathVariable Long id) {
        return conceptoPlanillaService.buscarPorId(id);
    }

    @GetMapping("/empresa/{empresaId}")
    public List<ConceptoPlanillaResponseDTO> listarPorEmpresa(@PathVariable Long empresaId) {
        return conceptoPlanillaService.listarPorEmpresa(empresaId);
    }

    @PostMapping("/empresa/{empresaId}")
    @ResponseStatus(HttpStatus.CREATED)
    public ConceptoPlanillaResponseDTO crear(
            @PathVariable Long empresaId,
            @Valid @RequestBody ConceptoPlanillaRequestDTO request
    ) {
        return conceptoPlanillaService.crear(empresaId, request);
    }

    @PutMapping("/{id}")
    public ConceptoPlanillaResponseDTO actualizar(
            @PathVariable Long id,
            @Valid @RequestBody ConceptoPlanillaRequestDTO request
    ) {
        return conceptoPlanillaService.actualizar(id, request);
    }

    @PatchMapping("/{id}/estado")
    public ConceptoPlanillaResponseDTO cambiarEstado(@PathVariable Long id, @RequestParam boolean activo) {
        return conceptoPlanillaService.cambiarEstado(id, activo);
    }

    @GetMapping("/codigo/{codigo}")
    public ConceptoPlanillaResponseDTO buscarPorCodigo(@PathVariable String codigo) {
        return conceptoPlanillaService.buscarPorCodigo(codigo);
    }
}