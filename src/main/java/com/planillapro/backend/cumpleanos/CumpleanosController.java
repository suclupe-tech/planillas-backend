package com.planillapro.backend.cumpleanos;

import com.planillapro.backend.security.AuthenticatedUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Solo ADMIN_EMPRESA y RRHH (ver SecurityConfig); siempre de la empresa del usuario. */
@RestController
@RequestMapping("/api/cumpleanos")
public class CumpleanosController {

    private final CumpleanosService service;
    private final AuthenticatedUserService usuarioActual;

    public CumpleanosController(CumpleanosService service, AuthenticatedUserService usuarioActual) {
        this.service = service;
        this.usuarioActual = usuarioActual;
    }

    @GetMapping
    public List<CumpleanosDTO> proximos(@RequestParam(defaultValue = "7") int dias) {
        return service.proximos(usuarioActual.obtenerEmpresaIdActual(), dias);
    }
}
