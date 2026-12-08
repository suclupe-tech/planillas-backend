package com.planillapro.backend.trabajador;

import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.trabajador.dto.TrabajadorRequestDTO;
import com.planillapro.backend.trabajador.dto.TrabajadorResponseDTO;
import org.springframework.stereotype.Service;
import java.time.LocalDate;


import java.util.List;

@Service
public class TrabajadorService {

    private final TrabajadorRepository trabajadorRepository;
    private final EmpresaRepository empresaRepository;
    private final AuthenticatedUserService authenticatedUserService;

    public TrabajadorService(
            TrabajadorRepository trabajadorRepository,
            EmpresaRepository empresaRepository,
            AuthenticatedUserService authenticatedUserService
    ) {
        this.trabajadorRepository = trabajadorRepository;
        this.empresaRepository = empresaRepository;
        this.authenticatedUserService = authenticatedUserService;
    }

    public TrabajadorResponseDTO crear(TrabajadorRequestDTO request) {
        validarAccesoEmpresa(request.getEmpresaId());

        if (trabajadorRepository.existsByEmpresaIdAndTipoDocumentoAndNumeroDocumento(
                request.getEmpresaId(),
                request.getTipoDocumento(),
                request.getNumeroDocumento()
        )) {
            throw new BusinessException("Ya existe un trabajador registrado con ese documento en esta empresa");
        }

        Empresa empresa = empresaRepository.findById(request.getEmpresaId())
                .orElseThrow(() -> new ResourceNotFoundException("Empresa no encontrada"));

        Trabajador trabajador = new Trabajador();
        trabajador.setEmpresa(empresa);
        trabajador.setTipoDocumento(request.getTipoDocumento());
        trabajador.setNumeroDocumento(request.getNumeroDocumento());
        trabajador.setNombres(request.getNombres());
        trabajador.setApellidos(request.getApellidos());
        trabajador.setFechaNacimiento(request.getFechaNacimiento());
        trabajador.setTelefono(request.getTelefono());
        trabajador.setEmail(request.getEmail());
        trabajador.setDireccion(request.getDireccion());
        trabajador.setFechaIngreso(request.getFechaIngreso());
        trabajador.setFechaCese(request.getFechaCese());
        trabajador.setCargo(request.getCargo());
        trabajador.setArea(request.getArea());
        trabajador.setTipoContrato(request.getTipoContrato());
        trabajador.setRegimenLaboral(request.getRegimenLaboral());
        trabajador.setSueldoBase(request.getSueldoBase());
        trabajador.setEstado("ACTIVO");
        aplicarDatosPrevisionales(trabajador, request);

        Trabajador trabajadorGuardado = trabajadorRepository.save(trabajador);

        return convertirAResponse(trabajadorGuardado);
    }

    public List<TrabajadorResponseDTO> listar() {
        String rolActual = authenticatedUserService.obtenerRolActual();

        if ("SUPER_ADMIN".equals(rolActual)) {
            return trabajadorRepository.findAll()
                    .stream()
                    .map(this::convertirAResponse)
                    .toList();
        }

        Long empresaIdActual = authenticatedUserService.obtenerEmpresaIdActual();

        return trabajadorRepository.findByEmpresaId(empresaIdActual)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<TrabajadorResponseDTO> listarPorEmpresa(Long empresaId) {
        validarAccesoEmpresa(empresaId);

        return trabajadorRepository.findByEmpresaId(empresaId)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public TrabajadorResponseDTO buscarPorId(Long id) {
        Trabajador trabajador = trabajadorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(trabajador.getEmpresa().getId());

        return convertirAResponse(trabajador);
    }

    public TrabajadorResponseDTO actualizar(Long id, TrabajadorRequestDTO request) {
        Trabajador trabajador = trabajadorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(trabajador.getEmpresa().getId());
        validarAccesoEmpresa(request.getEmpresaId());

        if (!trabajador.getEmpresa().getId().equals(request.getEmpresaId())) {
            throw new AccessDeniedAppException("No puedes cambiar el trabajador a otra empresa");
        }

        boolean documentoCambiado =
                !trabajador.getTipoDocumento().equals(request.getTipoDocumento())
                        || !trabajador.getNumeroDocumento().equals(request.getNumeroDocumento());

        if (documentoCambiado &&
                trabajadorRepository.existsByEmpresaIdAndTipoDocumentoAndNumeroDocumento(
                        request.getEmpresaId(),
                        request.getTipoDocumento(),
                        request.getNumeroDocumento()
                )) {
            throw new BusinessException("Ya existe un trabajador registrado con ese documento en esta empresa");
        }

        trabajador.setTipoDocumento(request.getTipoDocumento());
        trabajador.setNumeroDocumento(request.getNumeroDocumento());
        trabajador.setNombres(request.getNombres());
        trabajador.setApellidos(request.getApellidos());
        trabajador.setFechaNacimiento(request.getFechaNacimiento());
        trabajador.setTelefono(request.getTelefono());
        trabajador.setEmail(request.getEmail());
        trabajador.setDireccion(request.getDireccion());
        trabajador.setFechaIngreso(request.getFechaIngreso());
        trabajador.setFechaCese(request.getFechaCese());
        trabajador.setCargo(request.getCargo());
        trabajador.setArea(request.getArea());
        trabajador.setTipoContrato(request.getTipoContrato());
        trabajador.setRegimenLaboral(request.getRegimenLaboral());
        trabajador.setSueldoBase(request.getSueldoBase());
        aplicarDatosPrevisionales(trabajador, request);

        Trabajador trabajadorActualizado = trabajadorRepository.save(trabajador);

        return convertirAResponse(trabajadorActualizado);
    }

    public TrabajadorResponseDTO darDeBaja(Long id, LocalDate fechaCese) {
        Trabajador trabajador = trabajadorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if ("INACTIVO".equals(trabajador.getEstado())) {
            throw new BusinessException("El trabajador ya se encuentra dado de baja");
        }

        trabajador.setEstado("INACTIVO");
        trabajador.setFechaCese(fechaCese);

        Trabajador trabajadorActualizado = trabajadorRepository.save(trabajador);

        return convertirAResponse(trabajadorActualizado);
    }

    public TrabajadorResponseDTO reactivar(Long id) {
        Trabajador trabajador = trabajadorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if ("ACTIVO".equals(trabajador.getEstado())) {
            throw new BusinessException("El trabajador ya se encuentra activo");
        }

        trabajador.setEstado("ACTIVO");
        trabajador.setFechaCese(null);

        Trabajador trabajadorActualizado = trabajadorRepository.save(trabajador);

        return convertirAResponse(trabajadorActualizado);
    }

    private void validarAccesoEmpresa(Long empresaId) {
        String rolActual = authenticatedUserService.obtenerRolActual();

        if ("SUPER_ADMIN".equals(rolActual)) {
            return;
        }

        Long empresaIdActual = authenticatedUserService.obtenerEmpresaIdActual();

        if (!empresaIdActual.equals(empresaId)) {
            throw new AccessDeniedAppException("No tienes acceso a la información de esta empresa");
        }
    }

    private void aplicarDatosPrevisionales(Trabajador trabajador, TrabajadorRequestDTO request) {
        if (request.getTieneAsignacionFamiliar() != null) {
            trabajador.setTieneAsignacionFamiliar(request.getTieneAsignacionFamiliar());
        }

        if (request.getSistemaPension() == null) {
            return;
        }

        if ("AFP".equals(request.getSistemaPension())) {
            if (request.getAfp() == null || request.getTipoComisionAfp() == null) {
                throw new BusinessException("Si el trabajador está en AFP, debe indicar la AFP y el tipo de comisión");
            }

            trabajador.setSistemaPension("AFP");
            trabajador.setAfp(request.getAfp());
            trabajador.setTipoComisionAfp(request.getTipoComisionAfp());
            trabajador.setCuspp(request.getCuspp());
            return;
        }

        trabajador.setSistemaPension("ONP");
        trabajador.setAfp(null);
        trabajador.setTipoComisionAfp(null);
        trabajador.setCuspp(null);
    }

    private TrabajadorResponseDTO convertirAResponse(Trabajador trabajador) {
        TrabajadorResponseDTO response = new TrabajadorResponseDTO();

        response.setId(trabajador.getId());

        response.setEmpresaId(trabajador.getEmpresa().getId());
        response.setEmpresaRazonSocial(trabajador.getEmpresa().getRazonSocial());

        response.setTipoDocumento(trabajador.getTipoDocumento());
        response.setNumeroDocumento(trabajador.getNumeroDocumento());

        response.setNombres(trabajador.getNombres());
        response.setApellidos(trabajador.getApellidos());

        response.setFechaNacimiento(trabajador.getFechaNacimiento());
        response.setTelefono(trabajador.getTelefono());
        response.setEmail(trabajador.getEmail());
        response.setDireccion(trabajador.getDireccion());

        response.setFechaIngreso(trabajador.getFechaIngreso());
        response.setFechaCese(trabajador.getFechaCese());

        response.setCargo(trabajador.getCargo());
        response.setArea(trabajador.getArea());

        response.setTipoContrato(trabajador.getTipoContrato());
        response.setRegimenLaboral(trabajador.getRegimenLaboral());

        response.setSueldoBase(trabajador.getSueldoBase());

        response.setSistemaPension(trabajador.getSistemaPension());
        response.setAfp(trabajador.getAfp());
        response.setTipoComisionAfp(trabajador.getTipoComisionAfp());
        response.setCuspp(trabajador.getCuspp());
        response.setTieneAsignacionFamiliar(trabajador.getTieneAsignacionFamiliar());

        response.setEstado(trabajador.getEstado());

        response.setCreatedAt(trabajador.getCreatedAt());
        response.setUpdatedAt(trabajador.getUpdatedAt());

        return response;
    }
}