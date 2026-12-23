package com.planillapro.backend.cuenta;

import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planillapro.backend.cuenta.dto.CambiarPasswordDTO;
import com.planillapro.backend.cuenta.dto.PasswordCambiadaDTO;

import jakarta.validation.Valid;

/** La cuenta del usuario conectado (cualquier rol). */
@RestController
@RequestMapping("/api/cuenta")
public class CuentaController {

    private final CuentaService cuentaService;

    public CuentaController(CuentaService cuentaService) {
        this.cuentaService = cuentaService;
    }

    @PutMapping("/password")
    public PasswordCambiadaDTO cambiarPassword(@Valid @RequestBody CambiarPasswordDTO request) {
        return cuentaService.cambiarPassword(request);
    }
}
