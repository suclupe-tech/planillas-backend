package com.planillapro.backend.vacacion;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.planillapro.backend.vacacion.dto.AcumulacionRequestDTO;
import com.planillapro.backend.vacacion.dto.AcumulacionResponseDTO;
import com.planillapro.backend.vacacion.dto.AlertaVacacionesDTO;
import com.planillapro.backend.vacacion.dto.VacacionRequestDTO;
import com.planillapro.backend.vacacion.dto.VacacionResponseDTO;
import com.planillapro.backend.vacacion.dto.VacacionesTrabajadorDTO;

import jakarta.validation.Valid;

/** Bajo /api/trabajadores: mismos roles que gestionar trabajadores. */
@RestController
@RequestMapping("/api/trabajadores")
public class VacacionController {

    private final VacacionService vacacionService;

    public VacacionController(VacacionService vacacionService) {
        this.vacacionService = vacacionService;
    }

    @GetMapping("/{trabajadorId}/vacaciones")
    public VacacionesTrabajadorDTO obtener(
            @PathVariable Long trabajadorId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha
    ) {
        return vacacionService.obtener(trabajadorId, fecha);
    }

    @PostMapping("/{trabajadorId}/vacaciones")
    @ResponseStatus(HttpStatus.CREATED)
    public VacacionResponseDTO registrar(
            @PathVariable Long trabajadorId,
            @Valid @RequestBody VacacionRequestDTO request
    ) {
        return vacacionService.registrar(trabajadorId, request);
    }

    @DeleteMapping("/{trabajadorId}/vacaciones/{vacacionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long trabajadorId, @PathVariable Long vacacionId) {
        vacacionService.eliminar(trabajadorId, vacacionId);
    }

    @PostMapping("/{trabajadorId}/vacaciones/acumulaciones")
    @ResponseStatus(HttpStatus.CREATED)
    public AcumulacionResponseDTO registrarAcumulacion(
            @PathVariable Long trabajadorId,
            @Valid @RequestBody AcumulacionRequestDTO request
    ) {
        return vacacionService.registrarAcumulacion(trabajadorId, request);
    }

    @DeleteMapping("/{trabajadorId}/vacaciones/acumulaciones/{acumulacionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminarAcumulacion(@PathVariable Long trabajadorId, @PathVariable Long acumulacionId) {
        vacacionService.eliminarAcumulacion(trabajadorId, acumulacionId);
    }

    @GetMapping("/empresa/{empresaId}/vacaciones/alertas")
    public List<AlertaVacacionesDTO> alertas(@PathVariable Long empresaId) {
        return vacacionService.alertasEmpresa(empresaId);
    }
}
