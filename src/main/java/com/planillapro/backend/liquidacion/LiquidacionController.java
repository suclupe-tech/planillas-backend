package com.planillapro.backend.liquidacion;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.planillapro.backend.liquidacion.dto.LiquidacionRequestDTO;
import com.planillapro.backend.planilla.dto.BoletaPagoTrabajadorDTO;

import jakarta.validation.Valid;

/** Va bajo /api/trabajadores: mismos roles que gestionar trabajadores. */
@RestController
@RequestMapping("/api/trabajadores/{trabajadorId}/liquidacion")
public class LiquidacionController {

    private final LiquidacionService liquidacionService;

    public LiquidacionController(LiquidacionService liquidacionService) {
        this.liquidacionService = liquidacionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BoletaPagoTrabajadorDTO liquidar(
            @PathVariable Long trabajadorId,
            @Valid @RequestBody LiquidacionRequestDTO request
    ) {
        return liquidacionService.liquidar(trabajadorId, request);
    }
}
