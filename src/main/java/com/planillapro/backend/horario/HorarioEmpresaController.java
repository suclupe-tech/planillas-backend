package com.planillapro.backend.horario;

import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Horario semanal de la empresa (pantalla "Mi empresa"). */
@RestController
@RequestMapping("/api/empresas/{empresaId}/horario")
public class HorarioEmpresaController {

    private final HorarioEmpresaService service;

    public HorarioEmpresaController(HorarioEmpresaService service) {
        this.service = service;
    }

    @GetMapping
    public HorarioEmpresaDTO obtener(@PathVariable Long empresaId) {
        return service.obtener(empresaId);
    }

    @PutMapping
    public HorarioEmpresaDTO guardar(@PathVariable Long empresaId,
                                     @Valid @RequestBody HorarioEmpresaDTO request) {
        return service.guardar(empresaId, request);
    }
}
