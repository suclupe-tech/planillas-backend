package com.planillapro.backend.trabajador;

import com.planillapro.backend.periodo.PlanillasDesactualizadas;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.ocupacion.OcupacionSunat;
import com.planillapro.backend.ocupacion.OcupacionSunatRepository;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.planilla.DetallePlanillaRepository;
import com.planillapro.backend.trabajador.dto.PlanillaCerradaDTO;
import java.util.Comparator;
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
    private final OcupacionSunatRepository ocupacionSunatRepository;
    private final AuditoriaPlanillaService auditoria;
    private final DetallePlanillaRepository detallePlanillaRepository;
    private final PlanillasDesactualizadas planillas;

    /** Acción de auditoría cuando cambia algo que afecta el pago del trabajador. */
    public static final String ACCION_DATOS_PAGO = "CAMBIAR_DATOS_PAGO";
    public static final String ACCION_BAJA = "DAR_DE_BAJA_TRABAJADOR";
    public static final String ACCION_REACTIVAR = "REACTIVAR_TRABAJADOR";

    public TrabajadorService(
            TrabajadorRepository trabajadorRepository,
            EmpresaRepository empresaRepository,
            AuthenticatedUserService authenticatedUserService,
            OcupacionSunatRepository ocupacionSunatRepository,
            AuditoriaPlanillaService auditoria,
            DetallePlanillaRepository detallePlanillaRepository,
            PlanillasDesactualizadas planillas
    ) {
        this.planillas = planillas;
        this.auditoria = auditoria;
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.empresaRepository = empresaRepository;
        this.authenticatedUserService = authenticatedUserService;
        this.ocupacionSunatRepository = ocupacionSunatRepository;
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
        aplicarDatosTRegistro(trabajador, request);

        aplicarCodigoMarcacion(trabajador, request.getEmpresaId(), request.getCodigoMarcacion());

        Trabajador trabajadorGuardado = trabajadorRepository.save(trabajador);

        String excepciones = DatosPago.de(trabajadorGuardado).excepcionesIniciales();
        if (!excepciones.isEmpty()) {
            auditoria.registrar(empresa, null, trabajadorGuardado, null, ACCION_DATOS_PAGO,
                    recortar("Al registrarlo: " + excepciones));
        }
        planillas.marcarTodas(empresa.getId(), trabajadorGuardado.getId(), trabajadorGuardado.getFechaIngreso(), null,
                "se registró a " + nombre(trabajadorGuardado));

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

        DatosPago antes = DatosPago.de(trabajador);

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
        aplicarDatosTRegistro(trabajador, request);

        aplicarCodigoMarcacion(trabajador, request.getEmpresaId(), request.getCodigoMarcacion());

        Trabajador trabajadorActualizado = trabajadorRepository.save(trabajador);

        DatosPago despues = DatosPago.de(trabajadorActualizado);
        String cambios = antes.cambiosHacia(despues);
        if (antes.cambianLasFechas(despues)) {
            int cerradas = detallePlanillaRepository.periodosCerradosDelTrabajador(id).size();
            if (cerradas > 0) {
                cambios += " (ya tenía " + cerradas + (cerradas == 1 ? " planilla cerrada" : " planillas cerradas")
                        + ", que no se recalculan)";
            }
        }
        if (!cambios.isEmpty()) {
            auditoria.registrar(trabajadorActualizado.getEmpresa(), null, trabajadorActualizado, null,
                    ACCION_DATOS_PAGO, recortar(cambios));
            planillas.marcarTodas(trabajadorActualizado.getEmpresa().getId(), trabajadorActualizado.getId(), null, null,
                    "cambiaron los datos de pago de " + nombre(trabajadorActualizado));
        }

        return convertirAResponse(trabajadorActualizado);
    }

    /**
     * Planillas cerradas del trabajador, de la más reciente a la más antigua. El formulario las usa para
     * avisar que cambiar el ingreso o el cese no recalcula lo que ya se pagó.
     */
    public List<PlanillaCerradaDTO> planillasCerradas(Long id) {
        Trabajador trabajador = trabajadorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));
        validarAccesoEmpresa(trabajador.getEmpresa().getId());

        return detallePlanillaRepository.periodosCerradosDelTrabajador(id).stream()
                .sorted(Comparator.comparing(com.planillapro.backend.periodo.PeriodoPlanilla::getFechaFin,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .map(p -> new PlanillaCerradaDTO(p.getId(), p.getNombre(), p.getTipo(), p.getFechaFin()))
                .toList();
    }

    /** La descripción de la auditoría admite 500 caracteres. */
    private static String nombre(Trabajador t) {
        return t.getNombres() + " " + t.getApellidos();
    }

    private static String recortar(String texto) {
        return texto.length() <= 500 ? texto : texto.substring(0, 499) + "…";
    }

    public TrabajadorResponseDTO darDeBaja(Long id, LocalDate fechaCese) {
        Trabajador trabajador = trabajadorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if ("INACTIVO".equals(trabajador.getEstado())) {
            throw new BusinessException("El trabajador ya se encuentra dado de baja");
        }

        LocalDate ceseAnterior = trabajador.getFechaCese();
        trabajador.setEstado("INACTIVO");
        trabajador.setFechaCese(fechaCese);

        Trabajador trabajadorActualizado = trabajadorRepository.save(trabajador);

        auditoria.registrar(trabajadorActualizado.getEmpresa(), null, trabajadorActualizado, null, ACCION_BAJA,
                "Cese: " + DatosPago.fecha(fechaCese)
                        + (ceseAnterior != null && !ceseAnterior.equals(fechaCese)
                        ? " (antes: " + DatosPago.fecha(ceseAnterior) + ")" : ""));
        planillas.marcarTodas(trabajadorActualizado.getEmpresa().getId(), trabajadorActualizado.getId(), fechaCese, null,
                "se dio de baja a " + nombre(trabajadorActualizado));

        return convertirAResponse(trabajadorActualizado);
    }

    public TrabajadorResponseDTO reactivar(Long id) {
        Trabajador trabajador = trabajadorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if ("ACTIVO".equals(trabajador.getEstado())) {
            throw new BusinessException("El trabajador ya se encuentra activo");
        }

        LocalDate ceseAnterior = trabajador.getFechaCese();
        trabajador.setEstado("ACTIVO");
        trabajador.setFechaCese(null);

        Trabajador trabajadorActualizado = trabajadorRepository.save(trabajador);

        auditoria.registrar(trabajadorActualizado.getEmpresa(), null, trabajadorActualizado, null, ACCION_REACTIVAR,
                "Se quitó el cese (" + DatosPago.fecha(ceseAnterior) + ")");
        planillas.marcarTodas(trabajadorActualizado.getEmpresa().getId(), trabajadorActualizado.getId(), ceseAnterior, null,
                "se reactivó a " + nombre(trabajadorActualizado));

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

    /** Datos que pide SUNAT para dar de alta al trabajador en el T-Registro. */
    private void aplicarDatosTRegistro(Trabajador trabajador, TrabajadorRequestDTO request) {
        trabajador.setSexo(vacioANulo(request.getSexo()));
        trabajador.setCategoriaOcupacional(vacioANulo(request.getCategoriaOcupacional()));
        trabajador.setExcepcionDescanso(vacioANulo(request.getExcepcionDescanso()));
        trabajador.setExclusionJornada(vacioANulo(request.getExclusionJornada()));
        trabajador.setSituacionEducativa(vacioANulo(request.getSituacionEducativa()));
        trabajador.setModalidadContrato("PLAZO_FIJO".equals(trabajador.getTipoContrato())
                ? vacioANulo(request.getModalidadContrato()) : null);
        if (request.getDiscapacidad() != null) {
            trabajador.setDiscapacidad(request.getDiscapacidad());
        } else if (trabajador.getDiscapacidad() == null) {
            trabajador.setDiscapacidad(false);
        }

        String ocupacion = vacioANulo(request.getOcupacionCodigo());
        if (ocupacion != null) {
            OcupacionSunat o = ocupacionSunatRepository.findById(ocupacion)
                    .orElseThrow(() -> new BusinessException("La ocupación " + ocupacion + " no existe en la Tabla 30 de SUNAT"));
            if (!o.permite(trabajador.getCategoriaOcupacional())) {
                throw new BusinessException("La ocupación " + ocupacion + " no corresponde a la categoría "
                        + trabajador.getCategoriaOcupacional().toLowerCase());
            }
        }
        trabajador.setOcupacionCodigo(ocupacion);
    }

    private static String vacioANulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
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
        response.setCodigoMarcacion(trabajador.getCodigoMarcacion());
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
        response.setSexo(trabajador.getSexo());
        response.setCategoriaOcupacional(trabajador.getCategoriaOcupacional());
        response.setExcepcionDescanso(trabajador.getExcepcionDescanso());
        response.setExclusionJornada(trabajador.getExclusionJornada());
        response.setOcupacionCodigo(trabajador.getOcupacionCodigo());
        if (trabajador.getOcupacionCodigo() != null) {
            ocupacionSunatRepository.findById(trabajador.getOcupacionCodigo())
                    .ifPresent(o -> response.setOcupacionNombre(o.getNombre()));
        }
        response.setSituacionEducativa(trabajador.getSituacionEducativa());
        response.setModalidadContrato(trabajador.getModalidadContrato());
        response.setDiscapacidad(trabajador.getDiscapacidad());

        response.setEstado(trabajador.getEstado());

        response.setCreatedAt(trabajador.getCreatedAt());
        response.setUpdatedAt(trabajador.getUpdatedAt());

        return response;
    }

    /** El código de marcación es opcional pero no puede repetirse dentro de la empresa. */
    private void aplicarCodigoMarcacion(Trabajador trabajador, Long empresaId, String codigo) {
        String limpio = codigo == null || codigo.isBlank() ? null : codigo.trim();

        if (limpio != null) {
            trabajadorRepository.findByEmpresaIdAndCodigoMarcacion(empresaId, limpio)
                    .filter(otro -> !otro.getId().equals(trabajador.getId()))
                    .ifPresent(otro -> {
                        throw new BusinessException("El código de marcación " + limpio
                                + " ya está asignado a " + otro.getNombres() + " " + otro.getApellidos());
                    });
        }

        trabajador.setCodigoMarcacion(limpio);
    }
}
