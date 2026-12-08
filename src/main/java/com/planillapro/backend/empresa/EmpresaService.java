package com.planillapro.backend.empresa;

import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.empresa.dto.EmpresaRequestDTO;
import com.planillapro.backend.empresa.dto.EmpresaResponseDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;

import java.util.List;

@Service
public class EmpresaService {

    private final EmpresaRepository empresaRepository;
    private final AuthenticatedUserService authenticatedUserService;

    public EmpresaService(
            EmpresaRepository empresaRepository,
            AuthenticatedUserService authenticatedUserService
    ) {
        this.empresaRepository = empresaRepository;
        this.authenticatedUserService = authenticatedUserService;
    }

    public EmpresaResponseDTO crear(EmpresaRequestDTO request) {
        if (empresaRepository.existsByRuc(request.getRuc())) {
            throw new BusinessException("Ya existe una empresa registrada con ese RUC");
        }

        Empresa empresa = new Empresa();
        empresa.setRuc(request.getRuc());
        empresa.setRazonSocial(request.getRazonSocial());
        empresa.setNombreComercial(request.getNombreComercial());
        empresa.setDireccion(request.getDireccion());
        empresa.setTelefono(request.getTelefono());
        empresa.setEmail(request.getEmail());
        empresa.setRegimenLaboral(
                request.getRegimenLaboral() != null ? request.getRegimenLaboral() : "GENERAL"
        );
        aplicarDatosEditables(empresa, request);
        empresa.setEstado("ACTIVA");

        Empresa empresaGuardada = empresaRepository.save(empresa);

        return convertirAResponse(empresaGuardada);
    }

    public List<EmpresaResponseDTO> listar() {
        List<Empresa> empresas = authenticatedUserService.esSuperAdmin()
                ? empresaRepository.findAll()
                : empresaRepository.findById(authenticatedUserService.obtenerEmpresaIdActual())
                        .map(List::of)
                        .orElse(List.of());

        return empresas
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public EmpresaResponseDTO buscarPorId(Long id) {
        authenticatedUserService.validarAccesoEmpresa(id);

        Empresa empresa = empresaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa no encontrada"));

        return convertirAResponse(empresa);
    }

    /**
     * Actualiza los datos de la empresa. El ADMIN_EMPRESA solo puede editar la suya
     * y no puede cambiar el RUC (es la identidad de la empresa ante SUNAT).
     */
    @Transactional
    public EmpresaResponseDTO actualizar(Long id, EmpresaRequestDTO request) {
        authenticatedUserService.validarAccesoEmpresa(id);

        Empresa empresa = empresaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa no encontrada"));

        if (!empresa.getRuc().equals(request.getRuc())) {
            if (!authenticatedUserService.esSuperAdmin()) {
                throw new BusinessException("El RUC no se puede modificar. Contacta al administrador del sistema");
            }

            if (empresaRepository.existsByRuc(request.getRuc())) {
                throw new BusinessException("Ya existe una empresa registrada con ese RUC");
            }

            empresa.setRuc(request.getRuc());
        }

        empresa.setRazonSocial(request.getRazonSocial());
        empresa.setNombreComercial(request.getNombreComercial());
        empresa.setDireccion(request.getDireccion());
        empresa.setTelefono(request.getTelefono());
        empresa.setEmail(request.getEmail());

        if (request.getRegimenLaboral() != null) {
            empresa.setRegimenLaboral(request.getRegimenLaboral());
        }

        aplicarDatosEditables(empresa, request);

        return convertirAResponse(empresaRepository.save(empresa));
    }

    private void aplicarDatosEditables(Empresa empresa, EmpresaRequestDTO request) {
        empresa.setRepresentanteLegal(request.getRepresentanteLegal());
        empresa.setRepresentanteTipoDocumento(request.getRepresentanteTipoDocumento());
        empresa.setRepresentanteNumeroDocumento(request.getRepresentanteNumeroDocumento());
        empresa.setLogo(request.getLogo());
    }

    private EmpresaResponseDTO convertirAResponse(Empresa empresa) {
        EmpresaResponseDTO response = new EmpresaResponseDTO();
        response.setId(empresa.getId());
        response.setRuc(empresa.getRuc());
        response.setRazonSocial(empresa.getRazonSocial());
        response.setNombreComercial(empresa.getNombreComercial());
        response.setDireccion(empresa.getDireccion());
        response.setTelefono(empresa.getTelefono());
        response.setEmail(empresa.getEmail());
        response.setRegimenLaboral(empresa.getRegimenLaboral());
        response.setRepresentanteLegal(empresa.getRepresentanteLegal());
        response.setRepresentanteTipoDocumento(empresa.getRepresentanteTipoDocumento());
        response.setRepresentanteNumeroDocumento(empresa.getRepresentanteNumeroDocumento());
        response.setLogo(empresa.getLogo());
        response.setEstado(empresa.getEstado());
        response.setCreatedAt(empresa.getCreatedAt());
        response.setUpdatedAt(empresa.getUpdatedAt());

        return response;
    }
}