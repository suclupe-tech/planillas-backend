package com.planillapro.backend.suscripcion;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.suscripcion.dto.EstadoSuscripcionDTO;

/** Estado de pago de la empresa del usuario, para mostrar el aviso de vencimiento. */
@RestController
public class SuscripcionController {

    private final Suscripcion suscripcion;
    private final AuthenticatedUserService authenticatedUserService;

    public SuscripcionController(Suscripcion suscripcion, AuthenticatedUserService authenticatedUserService) {
        this.suscripcion = suscripcion;
        this.authenticatedUserService = authenticatedUserService;
    }

    @GetMapping("/api/suscripcion")
    public EstadoSuscripcionDTO actual() {
        return suscripcion.resumen(authenticatedUserService.obtenerUsuarioActual().getEmpresa().getPagadoHasta());
    }
}
