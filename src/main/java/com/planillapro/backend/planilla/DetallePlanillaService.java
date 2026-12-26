package com.planillapro.backend.planilla;

import com.planillapro.backend.periodo.PlanillasDesactualizadas;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.concepto.ConceptoPlanillaRepository;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.calculo.CalculadoraHorasExtra;
import com.planillapro.backend.planilla.calculo.IndemnizacionVacacional;
import com.planillapro.backend.planilla.dto.DetallePlanillaRequestDTO;
import com.planillapro.backend.planilla.dto.DetallePlanillaResponseDTO;
import com.planillapro.backend.planilla.dto.ResumenPlanillaPeriodoDTO;
import com.planillapro.backend.planilla.dto.ResumenPlanillaTrabajadorDTO;
import com.planillapro.backend.planilla.generacion.GeneradorBasico;
import com.planillapro.backend.planilla.generacion.GeneradorMensual;
import com.planillapro.backend.planilla.generacion.GeneradorPlanilla;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/**
 * Líneas de planilla: registro manual, resúmenes y generación. El cálculo de cada tipo
 * de planilla vive en su {@link GeneradorPlanilla}; la boleta, en {@link BoletaPagoService}.
 */
@Service
public class DetallePlanillaService {

    private final DetallePlanillaRepository detallePlanillaRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final TrabajadorRepository trabajadorRepository;
    private final ConceptoPlanillaRepository conceptoPlanillaRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final AuditoriaPlanillaService auditoriaPlanillaService;
    private final GeneradorMensual generadorMensual;
    private final GeneradorBasico generadorBasico;
    private final Map<String, GeneradorPlanilla> generadores;
    private final PlanillasDesactualizadas planillasDesactualizadas;

    public DetallePlanillaService(
            DetallePlanillaRepository detallePlanillaRepository,
            PeriodoPlanillaRepository periodoPlanillaRepository,
            TrabajadorRepository trabajadorRepository,
            ConceptoPlanillaRepository conceptoPlanillaRepository,
            AuthenticatedUserService authenticatedUserService,
            AuditoriaPlanillaService auditoriaPlanillaService,
            GeneradorMensual generadorMensual,
            GeneradorBasico generadorBasico,
            List<GeneradorPlanilla> generadores,
            PlanillasDesactualizadas planillasDesactualizadas
    ) {
        this.planillasDesactualizadas = planillasDesactualizadas;
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.conceptoPlanillaRepository = conceptoPlanillaRepository;
        this.authenticatedUserService = authenticatedUserService;
        this.auditoriaPlanillaService = auditoriaPlanillaService;
        this.generadorMensual = generadorMensual;
        this.generadorBasico = generadorBasico;
        this.generadores = generadores.stream()
                .collect(Collectors.toMap(GeneradorPlanilla::tipo, Function.identity()));
    }

    @Transactional
    public DetallePlanillaResponseDTO crear(DetallePlanillaRequestDTO request) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(request.getPeriodoPlanillaId())
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(periodo.getEmpresa().getId());

        if ("CERRADO".equals(periodo.getEstado())) {
            throw new BusinessException("No se puede registrar detalles en un periodo cerrado");
        }

        Trabajador trabajador = trabajadorRepository.findById(request.getTrabajadorId())
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if (!periodo.getEmpresa().getId().equals(trabajador.getEmpresa().getId())) {
            throw new BusinessException("El trabajador no pertenece a la empresa del periodo");
        }

        ConceptoPlanilla concepto = conceptoPlanillaRepository.findById(request.getConceptoPlanillaId())
                .orElseThrow(() -> new ResourceNotFoundException("Concepto de planilla no encontrado"));

        validarConceptoManual(periodo, concepto);

        if (detallePlanillaRepository.existsByPeriodoPlanillaIdAndTrabajadorIdAndConceptoPlanillaId(
                request.getPeriodoPlanillaId(),
                request.getTrabajadorId(),
                request.getConceptoPlanillaId()
        )) {
            throw new BusinessException("Ya existe este concepto registrado para el trabajador en este periodo");
        }

        DetallePlanilla detalle = new DetallePlanilla();
        detalle.setPeriodoPlanilla(periodo);
        detalle.setTrabajador(trabajador);
        detalle.setConceptoPlanilla(concepto);
        detalle.setTipo(concepto.getTipo());
        detalle.setMonto(request.getMonto());
        detalle.setObservacion(request.getObservacion());

        DetallePlanilla detalleGuardado = detallePlanillaRepository.save(detalle);

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                trabajador,
                detalleGuardado,
                "CREAR_DETALLE",
                "Se registró el concepto " + concepto.getCodigo()
                        + " por el monto " + detalleGuardado.getMonto()
        );

        generadorMensual.recalcular(periodo, trabajador);

        return convertirAResponse(detalleGuardado);
    }

    @Transactional
    public DetallePlanillaResponseDTO actualizar(Long id, DetallePlanillaRequestDTO request) {
        DetallePlanilla detalle = detallePlanillaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Detalle de planilla no encontrado"));

        PeriodoPlanilla periodoActual = detalle.getPeriodoPlanilla();

        authenticatedUserService.validarAccesoEmpresa(periodoActual.getEmpresa().getId());

        if ("CERRADO".equals(periodoActual.getEstado())) {
            throw new BusinessException("No se puede modificar detalles de un periodo cerrado");
        }

        PeriodoPlanilla nuevoPeriodo = periodoPlanillaRepository.findById(request.getPeriodoPlanillaId())
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        Trabajador trabajador = trabajadorRepository.findById(request.getTrabajadorId())
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        ConceptoPlanilla concepto = conceptoPlanillaRepository.findById(request.getConceptoPlanillaId())
                .orElseThrow(() -> new ResourceNotFoundException("Concepto de planilla no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(nuevoPeriodo.getEmpresa().getId());

        validarConceptoManual(nuevoPeriodo, concepto);
        authenticatedUserService.validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if ("CERRADO".equals(nuevoPeriodo.getEstado())) {
            throw new BusinessException("No se puede modificar detalles de un periodo cerrado");
        }

        if (!nuevoPeriodo.getEmpresa().getId().equals(trabajador.getEmpresa().getId())) {
            throw new BusinessException("El trabajador no pertenece a la empresa del periodo");
        }

        detallePlanillaRepository
                .findByPeriodoPlanillaIdAndTrabajadorIdAndConceptoPlanillaId(
                        request.getPeriodoPlanillaId(),
                        request.getTrabajadorId(),
                        request.getConceptoPlanillaId()
                )
                .ifPresent(detalleExistente -> {
                    if (!detalleExistente.getId().equals(id)) {
                        throw new BusinessException("Ya existe este concepto registrado para el trabajador en este periodo");
                    }
                });

        detalle.setPeriodoPlanilla(nuevoPeriodo);
        detalle.setTrabajador(trabajador);
        detalle.setConceptoPlanilla(concepto);
        detalle.setTipo(concepto.getTipo());
        detalle.setMonto(request.getMonto());
        detalle.setObservacion(request.getObservacion());

        DetallePlanilla detalleActualizado = detallePlanillaRepository.save(detalle);

        auditoriaPlanillaService.registrar(
                nuevoPeriodo.getEmpresa(),
                nuevoPeriodo,
                trabajador,
                detalleActualizado,
                "ACTUALIZAR_DETALLE",
                "Se actualizó el concepto " + concepto.getCodigo()
                        + " al monto " + detalleActualizado.getMonto()
        );

        generadorMensual.recalcular(nuevoPeriodo, trabajador);
        if (!nuevoPeriodo.getId().equals(periodoActual.getId())) {
            generadorMensual.recalcular(periodoActual, trabajador);
        }

        return convertirAResponse(detalleActualizado);
    }

    @Transactional
    public void eliminar(Long id) {
        DetallePlanilla detalle = detallePlanillaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Detalle de planilla no encontrado"));

        PeriodoPlanilla periodo = detalle.getPeriodoPlanilla();

        authenticatedUserService.validarAccesoEmpresa(periodo.getEmpresa().getId());

        if ("CERRADO".equals(periodo.getEstado())) {
            throw new BusinessException("No se puede eliminar detalles de un periodo cerrado");
        }
        if (!detalle.getConceptoPlanilla().esManual()) {
            throw new BusinessException("Este concepto lo calcula la planilla; no se puede quitar a mano");
        }

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                detalle.getTrabajador(),
                null,
                "ELIMINAR_DETALLE",
                "Se eliminó el detalle ID " + detalle.getId()
                        + " del concepto " + detalle.getConceptoPlanilla().getCodigo()
                        + " por el monto " + detalle.getMonto()
        );

        Trabajador trabajador = detalle.getTrabajador();
        detallePlanillaRepository.delete(detalle);
        detallePlanillaRepository.flush();
        generadorMensual.recalcular(periodo, trabajador);
    }

    public List<DetallePlanillaResponseDTO> listarPorPeriodo(Long periodoPlanillaId) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(periodoPlanillaId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(periodo.getEmpresa().getId());

        return detallePlanillaRepository.findByPeriodoPlanillaId(periodoPlanillaId)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<DetallePlanillaResponseDTO> listarPorTrabajador(Long trabajadorId) {
        Trabajador trabajador = trabajadorRepository.findById(trabajadorId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(trabajador.getEmpresa().getId());

        return detallePlanillaRepository.findByTrabajadorId(trabajadorId)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<DetallePlanillaResponseDTO> listarPorPeriodoYTrabajador(
            Long periodoPlanillaId,
            Long trabajadorId
    ) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(periodoPlanillaId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        Trabajador trabajador = trabajadorRepository.findById(trabajadorId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(periodo.getEmpresa().getId());
        authenticatedUserService.validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if (!periodo.getEmpresa().getId().equals(trabajador.getEmpresa().getId())) {
            throw new BusinessException("El trabajador no pertenece a la empresa del periodo");
        }

        return detallePlanillaRepository.findByPeriodoPlanillaIdAndTrabajadorId(
                        periodoPlanillaId,
                        trabajadorId
                )
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public ResumenPlanillaTrabajadorDTO calcularResumenTrabajador(
            Long periodoPlanillaId,
            Long trabajadorId
    ) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(periodoPlanillaId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        Trabajador trabajador = trabajadorRepository.findById(trabajadorId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(periodo.getEmpresa().getId());
        authenticatedUserService.validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if (!periodo.getEmpresa().getId().equals(trabajador.getEmpresa().getId())) {
            throw new BusinessException("El trabajador no pertenece a la empresa del periodo");
        }

        List<DetallePlanilla> detalles = detallePlanillaRepository
                .findByPeriodoPlanillaIdAndTrabajadorId(periodoPlanillaId, trabajadorId);

        BigDecimal totalIngresos = BigDecimal.ZERO;
        BigDecimal totalDescuentos = BigDecimal.ZERO;

        for (DetallePlanilla detalle : detalles) {
            if ("INGRESO".equals(detalle.getTipo())) {
                totalIngresos = totalIngresos.add(detalle.getMonto());
            }

            if ("DESCUENTO".equals(detalle.getTipo())) {
                totalDescuentos = totalDescuentos.add(detalle.getMonto());
            }
        }

        BigDecimal netoPagar = totalIngresos.subtract(totalDescuentos);

        ResumenPlanillaTrabajadorDTO response = new ResumenPlanillaTrabajadorDTO();

        response.setPeriodoPlanillaId(periodo.getId());
        response.setPeriodoNombre(periodo.getNombre());

        response.setTrabajadorId(trabajador.getId());
        response.setTrabajadorNombres(trabajador.getNombres());
        response.setTrabajadorApellidos(trabajador.getApellidos());
        response.setTrabajadorDocumento(trabajador.getNumeroDocumento());

        response.setTotalIngresos(totalIngresos);
        response.setTotalDescuentos(totalDescuentos);
        response.setNetoPagar(netoPagar);

        return response;
    }

    public ResumenPlanillaPeriodoDTO calcularResumenPeriodo(Long periodoPlanillaId) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(periodoPlanillaId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(periodo.getEmpresa().getId());

        List<DetallePlanilla> detalles = detallePlanillaRepository
                .findByPeriodoPlanillaId(periodoPlanillaId);

        List<Long> trabajadorIds = detalles.stream()
                .map(detalle -> detalle.getTrabajador().getId())
                .distinct()
                .toList();

        List<ResumenPlanillaTrabajadorDTO> resumenTrabajadores = trabajadorIds.stream()
                .map(trabajadorId -> calcularResumenTrabajador(periodoPlanillaId, trabajadorId))
                .toList();

        BigDecimal totalIngresos = BigDecimal.ZERO;
        BigDecimal totalDescuentos = BigDecimal.ZERO;
        BigDecimal totalNetoPagar = BigDecimal.ZERO;

        for (ResumenPlanillaTrabajadorDTO trabajador : resumenTrabajadores) {
            totalIngresos = totalIngresos.add(trabajador.getTotalIngresos());
            totalDescuentos = totalDescuentos.add(trabajador.getTotalDescuentos());
            totalNetoPagar = totalNetoPagar.add(trabajador.getNetoPagar());
        }

        ResumenPlanillaPeriodoDTO response = new ResumenPlanillaPeriodoDTO();

        response.setPeriodoPlanillaId(periodo.getId());
        response.setPeriodoNombre(periodo.getNombre());
        response.setTipo(periodo.getTipo());
        response.setEstado(periodo.getEstado());

        response.setTotalIngresos(totalIngresos);
        response.setTotalDescuentos(totalDescuentos);
        response.setTotalNetoPagar(totalNetoPagar);

        response.setCantidadTrabajadores(resumenTrabajadores.size());
        response.setTrabajadores(resumenTrabajadores);

        return response;
    }

    @Transactional
    public ResumenPlanillaPeriodoDTO generarPlanillaPeriodo(Long periodoPlanillaId) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(periodoPlanillaId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(periodo.getEmpresa().getId());

        if ("CERRADO".equals(periodo.getEstado())) {
            throw new BusinessException("No se puede generar una planilla en un periodo cerrado");
        }

        String tipo = periodo.getTipo() == null ? "" : periodo.getTipo().toUpperCase(Locale.ROOT);
        boolean mensual = TipoPlanilla.MENSUAL.equals(tipo);
        String antes = mensual ? planillasDesactualizadas.huella(periodoPlanillaId) : null;
        String variablesAntes = mensual ? planillasDesactualizadas.huellaVariables(periodoPlanillaId) : null;
        generadores.getOrDefault(tipo, generadorBasico).generar(periodo);
        detallePlanillaRepository.flush();
        planillasDesactualizadas.limpiar(periodo.getId()); // quedó con los datos actuales
        if (mensual && !antes.equals(planillasDesactualizadas.huella(periodoPlanillaId))) {
            planillasDesactualizadas.mensualRecalculada(periodo,
                    !variablesAntes.equals(planillasDesactualizadas.huellaVariables(periodoPlanillaId)));
        }

        return calcularResumenPeriodo(periodoPlanillaId);
    }

    /**
     * En la planilla mensual los conceptos automáticos se recalculan al generar,
     * así que un monto puesto a mano se perdería. Mejor avisar.
     */
    private void validarConceptoManual(PeriodoPlanilla periodo, ConceptoPlanilla concepto) {
        if (concepto.getEmpresaId() != null && !concepto.getEmpresaId().equals(periodo.getEmpresa().getId())) {
            throw new ResourceNotFoundException("Concepto de planilla no encontrado");
        }
        if (!"ACTIVO".equals(concepto.getEstado())) {
            throw new BusinessException("El concepto \"" + concepto.getNombre() + "\" está inactivo");
        }
        if (!concepto.esManual()) {
            String detalle = switch (concepto.getCodigo()) {
                case CalculadoraHorasExtra.HORAS_EXTRA -> "Las horas extra se pagan desde el registro de asistencia.";
                case CalculadoraHorasExtra.TRABAJO_DESCANSO ->
                        "El trabajo en día de descanso se paga desde el registro de asistencia.";
                case GeneradorMensual.SUELDO_BASICO -> "El sueldo básico se toma de la ficha del trabajador y los días laborados.";
                case GeneradorMensual.REMUNERACION_VACACIONAL -> "Las vacaciones se pagan desde el registro de vacaciones del trabajador.";
                case IndemnizacionVacacional.CODIGO -> "La indemnización vacacional se calcula desde el registro de vacaciones.";
                default -> "Este concepto se calcula automáticamente al generar la planilla.";
            };
            throw new BusinessException(detalle);
        }
        // Gratificación, CTS y liquidación no recalculan aportes sobre ingresos manuales.
        if (!TipoPlanilla.MENSUAL.equalsIgnoreCase(periodo.getTipo()) && "INGRESO".equals(concepto.getTipo())) {
            throw new BusinessException("Los ingresos manuales solo se registran en la planilla mensual; aquí solo descuentos");
        }
    }

    private DetallePlanillaResponseDTO convertirAResponse(DetallePlanilla detalle) {
        DetallePlanillaResponseDTO response = new DetallePlanillaResponseDTO();

        response.setId(detalle.getId());

        response.setPeriodoPlanillaId(detalle.getPeriodoPlanilla().getId());
        response.setPeriodoNombre(detalle.getPeriodoPlanilla().getNombre());

        response.setTrabajadorId(detalle.getTrabajador().getId());
        response.setTrabajadorNombres(detalle.getTrabajador().getNombres());
        response.setTrabajadorApellidos(detalle.getTrabajador().getApellidos());
        response.setTrabajadorDocumento(detalle.getTrabajador().getNumeroDocumento());

        response.setConceptoPlanillaId(detalle.getConceptoPlanilla().getId());
        response.setConceptoCodigo(detalle.getConceptoPlanilla().getCodigo());
        response.setConceptoNombre(detalle.getConceptoPlanilla().getNombre());
        response.setConceptoManual(detalle.getConceptoPlanilla().esManual());

        response.setTipo(detalle.getTipo());
        response.setMonto(detalle.getMonto());

        response.setObservacion(detalle.getObservacion());

        response.setCreatedAt(detalle.getCreatedAt());
        response.setUpdatedAt(detalle.getUpdatedAt());

        return response;
    }
}
