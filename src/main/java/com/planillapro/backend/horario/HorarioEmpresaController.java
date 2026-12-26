package com.planillapro.backend.horario;

import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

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

    /** Cancela un cambio de horario que todavía no empieza. */
    @DeleteMapping("/versiones/{vigenteDesde}")
    public HorarioEmpresaDTO cancelarProgramado(@PathVariable Long empresaId,
                                                @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vigenteDesde) {
        return cambioHorario.cancelarProgramado(empresaId, vigenteDesde);
    }
}
