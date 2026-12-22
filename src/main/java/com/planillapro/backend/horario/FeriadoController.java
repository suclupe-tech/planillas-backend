package com.planillapro.backend.horario;

import com.planillapro.backend.horario.dto.FeriadoDTO;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Feriados de la empresa (pantalla "Mi empresa"). */
@RestController
@RequestMapping("/api/empresas/{empresaId}/feriados")
public class FeriadoController {

    private final FeriadoService service;

    public FeriadoController(FeriadoService service) {
        this.service = service;
    }

    @GetMapping
    public List<FeriadoDTO> listar(@PathVariable Long empresaId, @RequestParam(required = false) Integer anio) {
        return service.listar(empresaId, anio != null ? anio : LocalDate.now().getYear());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FeriadoDTO crear(@PathVariable Long empresaId, @Valid @RequestBody FeriadoDTO request) {
        return service.crear(empresaId, request);
    }

    @DeleteMapping("/{feriadoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long empresaId, @PathVariable Long feriadoId) {
        service.eliminar(empresaId, feriadoId);
    }
}
