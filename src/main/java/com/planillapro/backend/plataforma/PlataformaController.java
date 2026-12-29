package com.planillapro.backend.plataforma;

import com.planillapro.backend.plataforma.dto.AltaEmpresaRequestDTO;
import com.planillapro.backend.plataforma.dto.EmpresaClienteDTO;
import com.planillapro.backend.plataforma.dto.EstadoEmpresaRequestDTO;
import com.planillapro.backend.plataforma.dto.PagoEmpresaRequestDTO;
import com.planillapro.backend.plataforma.dto.ResumenPlataformaDTO;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Panel del operador del SaaS. Solo SUPER_ADMIN (ver SecurityConfig). */
@RestController
@RequestMapping("/api/plataforma/empresas")
public class PlataformaController {

    private final PlataformaService plataformaService;

    public PlataformaController(PlataformaService plataformaService) {
        this.plataformaService = plataformaService;
    }

    @GetMapping
    public ResumenPlataformaDTO listar() {
        return plataformaService.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmpresaClienteDTO crear(@Valid @RequestBody AltaEmpresaRequestDTO request) {
        return plataformaService.crear(request);
    }

    @PatchMapping("/{id}/estado")
    public EmpresaClienteDTO cambiarEstado(@PathVariable Long id, @Valid @RequestBody EstadoEmpresaRequestDTO request) {
        return plataformaService.cambiarEstado(id, request.estado());
    }

    @PatchMapping("/{id}/pago")
    public EmpresaClienteDTO registrarPago(@PathVariable Long id, @RequestBody PagoEmpresaRequestDTO request) {
        return plataformaService.registrarPago(id, request.pagadoHasta());
    }
}
