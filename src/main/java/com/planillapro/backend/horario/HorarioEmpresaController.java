package com.planillapro.backend.horario;

import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Horario semanal de la empresa (pantalla "Mi empresa"). */
@RestController
@RequestMapping("/api/empresas/{empresaId}/horario")
public class HorarioEmpresaController {

    private final HorarioEmpresaService service;
    private final CambioHorarioService cambioHorario;

    public HorarioEmpresaController(HorarioEmpresaService service, CambioHorarioService cambioHorario) {
        this.service = service;
        this.cambioHorario = cambioHorario;
    }

    @GetMapping
    public HorarioEmpresaDTO obtener(@PathVariable Long empresaId) {
        return service.obtener(empresaId);
    }

    @PutMapping
    public HorarioEmpresaDTO guardar(@PathVariable Long empresaId,
                                     @Valid @RequestBody HorarioEmpresaDTO request) {
        return cambioHorario.guardar(empresaId, request);
    }
}
