package com.planillapro.backend.planilla;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.concepto.ConceptoPlanillaRepository;
import com.planillapro.backend.parametro.ParametroLegalService;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.dto.BoletaPagoDetalleDTO;
import com.planillapro.backend.planilla.dto.BoletaPagoTrabajadorDTO;
import com.planillapro.backend.planilla.dto.DetallePlanillaRequestDTO;
import com.planillapro.backend.planilla.dto.DetallePlanillaResponseDTO;
import com.planillapro.backend.planilla.dto.ResumenPlanillaPeriodoDTO;
import com.planillapro.backend.planilla.dto.ResumenPlanillaTrabajadorDTO;
import com.planillapro.backend.asistencia.Asistencia;
import com.planillapro.backend.asistencia.AsistenciaRepository;
import com.planillapro.backend.planilla.calculo.CalculadoraCts;
import com.planillapro.backend.planilla.calculo.CalculadoraLiquidacion;
import com.planillapro.backend.liquidacion.LiquidacionCese;
import com.planillapro.backend.liquidacion.LiquidacionCeseRepository;
import com.planillapro.backend.vacacion.Vacacion;
import com.planillapro.backend.vacacion.SaldoVacaciones;
import com.planillapro.backend.vacacion.VacacionRepository;
import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion;
import com.planillapro.backend.planilla.calculo.CalculadoraHorasExtra;
import com.planillapro.backend.planilla.calculo.CalculadoraPlanilla;
import com.planillapro.backend.planilla.calculo.DatosTrabajadorCalculo;
import com.planillapro.backend.planilla.calculo.IndemnizacionDespido;
import com.planillapro.backend.planilla.calculo.IndemnizacionVacacional;
import com.planillapro.backend.planilla.calculo.LineaCalculo;
import com.planillapro.backend.planilla.calculo.RemuneracionVariable;
import com.planillapro.backend.planilla.calculo.RentaQuinta;
import com.planillapro.backend.planilla.calculo.ParametrosCalculo;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DetallePlanillaService {

    public static final String TIPO_GRATIFICACION = "GRATIFICACION";
    public static final String TIPO_CTS = "CTS";
    public static final String TIPO_LIQUIDACION = "LIQUIDACION";

    private final DetallePlanillaRepository detallePlanillaRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final TrabajadorRepository trabajadorRepository;
    private final ConceptoPlanillaRepository conceptoPlanillaRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final AuditoriaPlanillaService auditoriaPlanillaService;
    private final CalculadoraPlanilla calculadoraPlanilla;
    private final CalculadoraGratificacion calculadoraGratificacion;
    private final ParametroLegalService parametroLegalService;
    private final AsistenciaRepository asistenciaRepository;
    private final CalculadoraHorasExtra calculadoraHorasExtra;
    private final CalculadoraCts calculadoraCts;
    private final CalculadoraLiquidacion calculadoraLiquidacion;
    private final LiquidacionCeseRepository liquidacionCeseRepository;
    private final VacacionRepository vacacionRepository;

    public DetallePlanillaService(
            DetallePlanillaRepository detallePlanillaRepository,
            PeriodoPlanillaRepository periodoPlanillaRepository,
            TrabajadorRepository trabajadorRepository,
            ConceptoPlanillaRepository conceptoPlanillaRepository,
            AuthenticatedUserService authenticatedUserService,
            AuditoriaPlanillaService auditoriaPlanillaService,
            CalculadoraPlanilla calculadoraPlanilla,
            CalculadoraGratificacion calculadoraGratificacion,
            ParametroLegalService parametroLegalService,
            AsistenciaRepository asistenciaRepository,
            CalculadoraHorasExtra calculadoraHorasExtra,
            CalculadoraCts calculadoraCts,
            CalculadoraLiquidacion calculadoraLiquidacion,
            LiquidacionCeseRepository liquidacionCeseRepository,
            VacacionRepository vacacionRepository
    ) {
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.conceptoPlanillaRepository = conceptoPlanillaRepository;
        this.authenticatedUserService = authenticatedUserService;
        this.auditoriaPlanillaService = auditoriaPlanillaService;
        this.calculadoraPlanilla = calculadoraPlanilla;
        this.calculadoraGratificacion = calculadoraGratificacion;
        this.parametroLegalService = parametroLegalService;
        this.asistenciaRepository = asistenciaRepository;
        this.calculadoraHorasExtra = calculadoraHorasExtra;
        this.calculadoraCts = calculadoraCts;
        this.calculadoraLiquidacion = calculadoraLiquidacion;
        this.liquidacionCeseRepository = liquidacionCeseRepository;
        this.vacacionRepository = vacacionRepository;
    }

    @Transactional
    public DetallePlanillaResponseDTO crear(DetallePlanillaRequestDTO request) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(request.       getPeriodoPlanillaId())
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        validarAccesoEmpresa(periodo.getEmpresa().getId());

        if ("CERRADO".equals(periodo.getEstado())) {
            throw new BusinessException("No se puede registrar detalles en un periodo cerrado");
        }

        Trabajador trabajador = trabajadorRepository.findById(request.getTrabajadorId())
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(trabajador.getEmpresa().getId());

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

        recalcularTrabajador(periodo, trabajador);

        return convertirAResponse(detalleGuardado);
    }

    @Transactional
    public DetallePlanillaResponseDTO actualizar(Long id, DetallePlanillaRequestDTO request) {
        DetallePlanilla detalle = detallePlanillaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Detalle de planilla no encontrado"));

        PeriodoPlanilla periodoActual = detalle.getPeriodoPlanilla();

        validarAccesoEmpresa(periodoActual.getEmpresa().getId());

        if ("CERRADO".equals(periodoActual.getEstado())) {
            throw new BusinessException("No se puede modificar detalles de un periodo cerrado");
        }

        PeriodoPlanilla nuevoPeriodo = periodoPlanillaRepository.findById(request.getPeriodoPlanillaId())
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        Trabajador trabajador = trabajadorRepository.findById(request.getTrabajadorId())
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        ConceptoPlanilla concepto = conceptoPlanillaRepository.findById(request.getConceptoPlanillaId())
                .orElseThrow(() -> new ResourceNotFoundException("Concepto de planilla no encontrado"));

        validarAccesoEmpresa(nuevoPeriodo.getEmpresa().getId());

        validarConceptoManual(nuevoPeriodo, concepto);
        validarAccesoEmpresa(trabajador.getEmpresa().getId());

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

        recalcularTrabajador(nuevoPeriodo, trabajador);
        if (!nuevoPeriodo.getId().equals(periodoActual.getId())) {
            recalcularTrabajador(periodoActual, trabajador);
        }

        return convertirAResponse(detalleActualizado);
    }

    @Transactional
    public void eliminar(Long id) {
        DetallePlanilla detalle = detallePlanillaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Detalle de planilla no encontrado"));

        PeriodoPlanilla periodo = detalle.getPeriodoPlanilla();

        validarAccesoEmpresa(periodo.getEmpresa().getId());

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
        recalcularTrabajador(periodo, trabajador);
    }

    public List<DetallePlanillaResponseDTO> listarPorPeriodo(Long periodoPlanillaId) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(periodoPlanillaId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        validarAccesoEmpresa(periodo.getEmpresa().getId());

        return detallePlanillaRepository.findByPeriodoPlanillaId(periodoPlanillaId)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<DetallePlanillaResponseDTO> listarPorTrabajador(Long trabajadorId) {
        Trabajador trabajador = trabajadorRepository.findById(trabajadorId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(trabajador.getEmpresa().getId());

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

        validarAccesoEmpresa(periodo.getEmpresa().getId());
        validarAccesoEmpresa(trabajador.getEmpresa().getId());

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

        validarAccesoEmpresa(periodo.getEmpresa().getId());
        validarAccesoEmpresa(trabajador.getEmpresa().getId());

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

        validarAccesoEmpresa(periodo.getEmpresa().getId());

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

        validarAccesoEmpresa(periodo.getEmpresa().getId());

        if ("CERRADO".equals(periodo.getEstado())) {
            throw new BusinessException("No se puede generar una planilla en un periodo cerrado");
        }

        if (TIPO_GRATIFICACION.equalsIgnoreCase(periodo.getTipo())) {
            return generarGratificacion(periodo);
        }

        if (TIPO_CTS.equalsIgnoreCase(periodo.getTipo())) {
            return generarCts(periodo);
        }

        if (TIPO_LIQUIDACION.equalsIgnoreCase(periodo.getTipo())) {
            return generarLiquidacion(periodo);
        }

        boolean esMensual = "MENSUAL".equalsIgnoreCase(periodo.getTipo());

        // En la planilla mensual también entran quienes cesaron dentro del mes:
        // se les pagan los días trabajados (la liquidación cubre solo los beneficios truncos).
        List<Trabajador> trabajadoresActivos = esMensual
                ? trabajadorRepository.findByEmpresaId(periodo.getEmpresa().getId()).stream()
                        .filter(t -> "ACTIVO".equals(t.getEstado())
                                || (t.getFechaCese() != null && dentroDe(t.getFechaCese(), periodo)))
                        .toList()
                : trabajadorRepository.findByEmpresaIdAndEstado(periodo.getEmpresa().getId(), "ACTIVO");
        String resultado;

        if (esMensual) {
            int conSueldoProrrateado = calcularConceptosAutomaticos(periodo, trabajadoresActivos);
            resultado = ". Se calcularon sueldo, asignación familiar, horas extra, AFP/ONP y EsSalud"
                    + (conSueldoProrrateado > 0
                            ? ". Sueldos prorrateados por días laborados: " + conSueldoProrrateado
                            : "")
                    + ".";
        } else {
            resultado = ". Detalles de sueldo creados: " + crearSueldosFaltantes(periodo, trabajadoresActivos)
                    + ". Periodo no MENSUAL: no se calcularon AFP/ONP ni EsSalud.";
        }

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                null,
                null,
                "GENERAR_PLANILLA",
                "Se generó la planilla automática. Trabajadores activos procesados: "
                        + trabajadoresActivos.size()
                        + resultado
        );

        return calcularResumenPeriodo(periodoPlanillaId);
    }

    /**
     * Planilla de gratificación: no lleva sueldo básico ni descuentos,
     * solo gratificación y bonificación extraordinaria de cada trabajador activo.
     */
    /**
     * CTS del semestre: usa la gratificación y las horas extra ya registradas
     * en las planillas del mismo semestre.
     */
    private ResumenPlanillaPeriodoDTO generarCts(PeriodoPlanilla periodo) {
        String regimenLaboral = periodo.getEmpresa().getRegimenLaboral();

        calculadoraCts.validarRegimen(regimenLaboral);
        calculadoraCts.validarSemestre(periodo.getFechaInicio(), periodo.getFechaFin());

        LocalDate fecha = periodo.getFechaFin();
        CalculadoraCts.Parametros parametros = new CalculadoraCts.Parametros(
                parametroLegalService.obtenerValor(ParametroLegalService.RMV, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.ASIGNACION_FAMILIAR_PORCENTAJE, fecha)
        );

        Map<String, ConceptoPlanilla> conceptos = buscarConceptos(Set.of(CalculadoraCts.CTS));

        // Planillas del semestre de las que salen la gratificación y las horas extra.
        List<PeriodoPlanilla> periodosEmpresa = periodoPlanillaRepository.findByEmpresaId(periodo.getEmpresa().getId());
        List<PeriodoPlanilla> gratificaciones = periodosEmpresa.stream()
                .filter(p -> TIPO_GRATIFICACION.equalsIgnoreCase(p.getTipo()))
                .filter(p -> dentroDe(p.getFechaFin(), periodo))
                .toList();
        List<PeriodoPlanilla> mensuales = periodosEmpresa.stream()
                .filter(p -> "MENSUAL".equalsIgnoreCase(p.getTipo()))
                .filter(p -> dentroDe(p.getFechaInicio(), periodo))
                .toList();

        List<Trabajador> trabajadoresActivos = trabajadorRepository
                .findByEmpresaIdAndEstado(periodo.getEmpresa().getId(), "ACTIVO");

        int conCts = 0;
        int sinGratificacion = 0;

        for (Trabajador trabajador : trabajadoresActivos) {
            List<DetallePlanilla> detalles = detallePlanillaRepository
                    .findByPeriodoPlanillaIdAndTrabajadorId(periodo.getId(), trabajador.getId());

            BigDecimal gratificacion = gratificaciones.stream()
                    .map(p -> montoConcepto(p, trabajador, CalculadoraGratificacion.GRATIFICACION))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, List<BigDecimal>> variablesPorMes = variablesPorMes(trabajador, mensuales);

            CalculadoraCts.Resultado resultado = calculadoraCts.calcular(
                    new CalculadoraCts.Datos(
                            regimenLaboral,
                            trabajador.getSueldoBase(),
                            Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()),
                            trabajador.getFechaIngreso(),
                            periodo.getFechaInicio(),
                            periodo.getFechaFin(),
                            gratificacion,
                            variablesPorMes
                    ),
                    parametros
            );

            List<LineaCalculo> lineas = List.of();
            if (resultado != null) {
                conCts++;
                if (gratificacion.signum() == 0) {
                    sinGratificacion++;
                }
                lineas = List.of(new LineaCalculo(CalculadoraCts.CTS, resultado.monto(), resultado.descripcion()));
            }

            guardarLineas(periodo, trabajador, detalles, lineas, conceptos, Set.of(CalculadoraCts.CTS));
        }

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                null,
                null,
                "GENERAR_PLANILLA",
                "Se calculó la CTS (" + regimenLaboral + "). Trabajadores activos: "
                        + trabajadoresActivos.size()
                        + ". Con CTS: " + conCts
                        + (sinGratificacion > 0
                                ? ". Sin gratificación registrada en el semestre: " + sinGratificacion
                                : "")
                        + "."
        );

        return calcularResumenPeriodo(periodo.getId());
    }

    /** Liquidación de un solo trabajador: CTS, gratificación y vacaciones truncas. */
    private ResumenPlanillaPeriodoDTO generarLiquidacion(PeriodoPlanilla periodo) {
        LiquidacionCese liquidacion = liquidacionCeseRepository.findByPeriodoPlanillaId(periodo.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Datos de liquidación no encontrados"));
        Trabajador trabajador = liquidacion.getTrabajador();
        LocalDate cese = liquidacion.getFechaCese();
        String regimenLaboral = periodo.getEmpresa().getRegimenLaboral();

        // Gratificación y horas extra ya pagadas en el semestre CTS en curso.
        LocalDate inicioCts = CalculadoraLiquidacion.inicioSemestreCts(cese);
        List<PeriodoPlanilla> periodosEmpresa = periodoPlanillaRepository.findByEmpresaId(periodo.getEmpresa().getId());
        BigDecimal gratificacion = periodosEmpresa.stream()
                .filter(p -> TIPO_GRATIFICACION.equalsIgnoreCase(p.getTipo()))
                .filter(p -> !p.getFechaFin().isBefore(inicioCts) && !p.getFechaFin().isAfter(cese))
                .map(p -> montoConcepto(p, trabajador, CalculadoraGratificacion.GRATIFICACION))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // Remuneraciones variables: semestre CTS, semestre de gratificación y 6 meses antes del cese.
        LocalDate inicioGrati = cese.getMonthValue() <= 6
                ? LocalDate.of(cese.getYear(), 1, 1) : LocalDate.of(cese.getYear(), 7, 1);
        Map<String, List<BigDecimal>> variablesCts = variablesPorMes(trabajador,
                mensualesEntre(periodosEmpresa, inicioCts, cese));
        Map<String, List<BigDecimal>> variablesGrati = variablesPorMes(trabajador,
                mensualesEntre(periodosEmpresa, inicioGrati, cese));
        RemuneracionVariable.Promedio variables = promedioSeisMesesAntes(trabajador, periodosEmpresa, cese);

        List<LineaCalculo> lineas = calculadoraLiquidacion.calcular(
                new CalculadoraLiquidacion.Datos(
                        regimenLaboral,
                        trabajador.getSistemaPension(),
                        trabajador.getSueldoBase(),
                        Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()),
                        trabajador.getFechaIngreso(),
                        cese,
                        liquidacion.getDiasVacacionesPendientes(),
                        gratificacion,
                        variablesCts,
                        variablesGrati,
                        variables
                ),
                obtenerParametros(trabajador, cese),
                parametroLegalService.obtenerValor(ParametroLegalService.BONIFICACION_EXTRAORDINARIA_PORCENTAJE, cese)
        );

        // Indemnización vacacional: años vencidos hasta el cese que no se pagaron en una planilla mensual.
        // Cuenta como pagada si está en una planilla cerrada o de un mes anterior al del cese
        // (la planilla del mes del cese ya no la incluye al regenerarse).
        List<SaldoVacaciones.Vencimiento> sinPagar = SaldoVacaciones.vencimientos(regimenLaboral,
                        trabajador.getFechaIngreso(), cese,
                        vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajador.getId()))
                .stream()
                .filter(v -> periodosEmpresa.stream()
                        .filter(p -> "MENSUAL".equalsIgnoreCase(p.getTipo()))
                        .filter(p -> dentroDe(v.fechaVencimiento(), p))
                        .filter(p -> "CERRADO".equalsIgnoreCase(p.getEstado())
                                || p.getFechaFin().isBefore(cese.withDayOfMonth(1)))
                        .noneMatch(p -> montoConcepto(p, trabajador, IndemnizacionVacacional.CODIGO).signum() > 0))
                .toList();
        ParametrosCalculo parametrosCese = obtenerParametros(trabajador, cese);
        BigDecimal remuneracionCese = trabajador.getSueldoBase()
                .add(calculadoraPlanilla.asignacionFamiliar(regimenLaboral,
                        Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()), parametrosCese))
                .add(variables.total());
        LineaCalculo indemnizacion = IndemnizacionVacacional.linea(sinPagar, remuneracionCese);
        lineas = new java.util.ArrayList<>(lineas);
        if (indemnizacion != null) {
            lineas.add(indemnizacion);
        }

        // Indemnización por despido arbitrario (no paga aportes).
        LineaCalculo despido = null;
        if (DESPIDO_ARBITRARIO.equals(liquidacion.getMotivoCese())) {
            despido = IndemnizacionDespido.calcular(regimenLaboral, PLAZO_FIJO.equals(trabajador.getTipoContrato()),
                    remuneracionCese, trabajador.getFechaIngreso(), cese, liquidacion.getFechaFinContrato());
            if (despido != null) {
                lineas.add(despido);
            }
        }

        // Retención final de quinta: impuesto sobre lo percibido en el año (sin proyectar) menos lo retenido.
        Set<String> codigosLiquidacion = new HashSet<>(CalculadoraLiquidacion.CONCEPTOS_AUTOMATICOS);
        codigosLiquidacion.add(RentaQuinta.CODIGO);
        Map<String, ConceptoPlanilla> conceptosLiquidacion = buscarConceptos(codigosLiquidacion);
        List<DetallePlanilla> detalles = detallePlanillaRepository
                .findByPeriodoPlanillaIdAndTrabajadorId(periodo.getId(), trabajador.getId());
        BigDecimal percibidoAnio = sumarAfectoQuinta(lineas, conceptosLiquidacion)
                .add(afectoQuinta(detalles.stream()
                        .filter(d -> !codigosLiquidacion.contains(d.getConceptoPlanilla().getCodigo()))
                        .toList()));
        BigDecimal retenido = BigDecimal.ZERO;
        for (PeriodoPlanilla p : periodosEmpresa) {
            boolean mensual = "MENSUAL".equalsIgnoreCase(p.getTipo()) && !p.getFechaInicio().isAfter(cese);
            boolean grati = TIPO_GRATIFICACION.equalsIgnoreCase(p.getTipo()) && p.getFechaFin().isBefore(cese);
            if (p.getFechaFin().getYear() != cese.getYear() || !(mensual || grati)) {
                continue;
            }
            List<DetallePlanilla> det = detallePlanillaRepository
                    .findByPeriodoPlanillaIdAndTrabajadorId(p.getId(), trabajador.getId());
            percibidoAnio = percibidoAnio.add(afectoQuinta(det));
            retenido = retenido.add(montoCodigo(det, RentaQuinta.CODIGO));
        }
        LineaCalculo quinta = RentaQuinta.calcularCese(percibidoAnio,
                parametroLegalService.obtenerValor(ParametroLegalService.UIT, cese), retenido);
        if (quinta != null) {
            lineas.add(quinta);
        }

        guardarLineas(periodo, trabajador, detalles, lineas, conceptosLiquidacion, codigosLiquidacion);

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                trabajador,
                null,
                "GENERAR_PLANILLA",
                "Se calculó la liquidación por cese (" + liquidacion.getMotivoCese() + ", " + cese + ")."
                        + (gratificacion.signum() == 0 ? " Sin gratificación registrada en el semestre CTS." : "")
                        + (DESPIDO_ARBITRARIO.equals(liquidacion.getMotivoCese()) && despido == null
                                ? " Sin indemnización por despido: cesó dentro del periodo de prueba (3 meses)." : "")
        );

        return calcularResumenPeriodo(periodo.getId());
    }

    /** La bonificación extraordinaria se muestra justo después de la gratificación (trunca o no). */
    static List<BoletaPagoDetalleDTO> bonificacionTrasGratificacion(List<BoletaPagoDetalleDTO> ingresos) {
        List<BoletaPagoDetalleDTO> ordenados = new java.util.ArrayList<>(ingresos);
        Optional<BoletaPagoDetalleDTO> bonificacion = ordenados.stream()
                .filter(l -> CalculadoraGratificacion.BONIFICACION_EXTRAORDINARIA.equals(l.getConceptoCodigo()))
                .findFirst();
        if (bonificacion.isEmpty()) {
            return ordenados;
        }
        ordenados.remove(bonificacion.get());
        int posicion = -1;
        for (int i = 0; i < ordenados.size(); i++) {
            String codigo = ordenados.get(i).getConceptoCodigo();
            if (CalculadoraGratificacion.GRATIFICACION.equals(codigo)
                    || CalculadoraLiquidacion.GRATIFICACION_TRUNCA.equals(codigo)) {
                posicion = i;
            }
        }
        ordenados.add(posicion + 1 == 0 ? ordenados.size() : posicion + 1, bonificacion.get());
        return ordenados;
    }

    private static boolean dentroDe(LocalDate fecha, PeriodoPlanilla periodo) {
        return fecha != null && !fecha.isBefore(periodo.getFechaInicio()) && !fecha.isAfter(periodo.getFechaFin());
    }

    private BigDecimal montoConcepto(PeriodoPlanilla periodo, Trabajador trabajador, String codigo) {
        return detallePlanillaRepository.findByPeriodoPlanillaIdAndTrabajadorId(periodo.getId(), trabajador.getId())
                .stream()
                .filter(d -> codigo.equals(d.getConceptoPlanilla().getCodigo()))
                .map(DetallePlanilla::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private ResumenPlanillaPeriodoDTO generarGratificacion(PeriodoPlanilla periodo) {
        String regimenLaboral = periodo.getEmpresa().getRegimenLaboral();

        calculadoraGratificacion.validarRegimen(regimenLaboral);
        calculadoraGratificacion.validarSemestre(periodo.getFechaInicio(), periodo.getFechaFin());

        LocalDate fecha = periodo.getFechaFin();

        CalculadoraGratificacion.ParametrosGratificacion parametros =
                new CalculadoraGratificacion.ParametrosGratificacion(
                        parametroLegalService.obtenerValor(ParametroLegalService.RMV, fecha),
                        parametroLegalService.obtenerValor(ParametroLegalService.ASIGNACION_FAMILIAR_PORCENTAJE, fecha),
                        parametroLegalService.obtenerValor(
                                ParametroLegalService.BONIFICACION_EXTRAORDINARIA_PORCENTAJE, fecha)
                );

        Map<String, ConceptoPlanilla> conceptos = buscarConceptos(CalculadoraGratificacion.CONCEPTOS_AUTOMATICOS);

        List<Trabajador> trabajadoresActivos = trabajadorRepository
                .findByEmpresaIdAndEstado(periodo.getEmpresa().getId(), "ACTIVO");

        int conGratificacion = 0;
        List<PeriodoPlanilla> mensualesSemestre = mensualesEntre(
                periodoPlanillaRepository.findByEmpresaId(periodo.getEmpresa().getId()),
                periodo.getFechaInicio(), periodo.getFechaFin());

        for (Trabajador trabajador : trabajadoresActivos) {
            List<DetallePlanilla> detalles = detallePlanillaRepository
                    .findByPeriodoPlanillaIdAndTrabajadorId(periodo.getId(), trabajador.getId());

            List<LineaCalculo> lineas = calculadoraGratificacion.calcular(
                    new CalculadoraGratificacion.DatosGratificacion(
                            regimenLaboral,
                            trabajador.getSueldoBase(),
                            Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()),
                            trabajador.getFechaIngreso(),
                            periodo.getFechaInicio(),
                            periodo.getFechaFin(),
                            variablesPorMes(trabajador, mensualesSemestre)
                    ),
                    parametros
            );

            if (!lineas.isEmpty()) {
                conGratificacion++;
            }

            guardarLineas(periodo, trabajador, detalles, lineas, conceptos,
                    CalculadoraGratificacion.CONCEPTOS_AUTOMATICOS);
        }

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                null,
                null,
                "GENERAR_PLANILLA",
                "Se calculó la gratificación (" + regimenLaboral + "). Trabajadores activos: "
                        + trabajadoresActivos.size()
                        + ". Con gratificación: "
                        + conGratificacion
                        + "."
        );

        return calcularResumenPeriodo(periodo.getId());
    }

    public BoletaPagoTrabajadorDTO generarBoletaTrabajador(
        Long periodoPlanillaId,
        Long trabajadorId
    ) {
        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(periodoPlanillaId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        Trabajador trabajador = trabajadorRepository.findById(trabajadorId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        validarAccesoEmpresa(periodo.getEmpresa().getId());
        validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if (!periodo.getEmpresa().getId().equals(trabajador.getEmpresa().getId())) {
            throw new BusinessException("El trabajador no pertenece a la empresa del periodo");
        }

        // Orden fijo del catálogo de conceptos (sueldo, asignación, horas extra...),
        // no el orden en que se guardaron.
        List<DetallePlanilla> detalles = detallePlanillaRepository
                .findByPeriodoPlanillaIdAndTrabajadorId(periodoPlanillaId, trabajadorId)
                .stream()
                .sorted(java.util.Comparator.comparing(d -> d.getConceptoPlanilla().getId()))
                .toList();

        List<BoletaPagoDetalleDTO> ingresos = detalles.stream()
                .filter(detalle -> "INGRESO".equals(detalle.getTipo()))
                .map(this::convertirABoletaDetalle)
                .toList();

        List<BoletaPagoDetalleDTO> descuentos = detalles.stream()
                .filter(detalle -> "DESCUENTO".equals(detalle.getTipo()))
                .map(this::convertirABoletaDetalle)
                .toList();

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

        List<BoletaPagoDetalleDTO> aportes = detalles.stream()
                .filter(detalle -> "APORTE_EMPLEADOR".equals(detalle.getTipo()))
                .map(this::convertirABoletaDetalle)
                .toList();

        BigDecimal totalAportes = aportes.stream()
                .map(BoletaPagoDetalleDTO::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BoletaPagoTrabajadorDTO response = new BoletaPagoTrabajadorDTO();

        response.setEmpresaId(periodo.getEmpresa().getId());
        response.setEmpresaRazonSocial(periodo.getEmpresa().getRazonSocial());
        response.setEmpresaRuc(periodo.getEmpresa().getRuc());
        response.setEmpresaDireccion(periodo.getEmpresa().getDireccion());

        response.setPeriodoPlanillaId(periodo.getId());
        response.setPeriodoNombre(periodo.getNombre());
        response.setPeriodoTipo(periodo.getTipo());
        response.setPeriodoEstado(periodo.getEstado());
        response.setFechaEmision(LocalDate.now());

        response.setTrabajadorId(trabajador.getId());
        response.setTrabajadorNombres(trabajador.getNombres());
        response.setTrabajadorApellidos(trabajador.getApellidos());
        response.setTrabajadorDocumento(trabajador.getNumeroDocumento());
        response.setCargo(trabajador.getCargo());
        response.setArea(trabajador.getArea());

        response.setIngresos(bonificacionTrasGratificacion(ingresos));
        response.setDescuentos(descuentos);

        response.setTotalIngresos(totalIngresos);
        response.setTotalDescuentos(totalDescuentos);
        response.setNetoPagar(netoPagar);

        response.setAportesEmpleador(aportes);
        response.setTotalAportesEmpleador(totalAportes);

        response.setEmpresaRegimenLaboral(periodo.getEmpresa().getRegimenLaboral());
        response.setRepresentanteLegal(periodo.getEmpresa().getRepresentanteLegal());
        response.setRepresentanteTipoDocumento(periodo.getEmpresa().getRepresentanteTipoDocumento());
        response.setRepresentanteNumeroDocumento(periodo.getEmpresa().getRepresentanteNumeroDocumento());

        response.setTrabajadorTipoDocumento(trabajador.getTipoDocumento());
        response.setTrabajadorFechaIngreso(trabajador.getFechaIngreso());
        response.setSueldoBase(trabajador.getSueldoBase());
        response.setSistemaPension(trabajador.getSistemaPension());
        response.setAfp(trabajador.getAfp());
        response.setTipoComisionAfp(trabajador.getTipoComisionAfp());
        response.setCuspp(trabajador.getCuspp());

        response.setTrabajadorFechaCese(trabajador.getFechaCese());
        response.setMotivoCese(trabajador.getMotivoCese());
        response.setPeriodoFechaInicio(periodo.getFechaInicio());
        response.setPeriodoFechaFin(periodo.getFechaFin());
        response.setDiasLaborados(calcularDiasLaborados(periodo, trabajador));
        // Solo en la planilla mensual: es donde se pagan las horas extra.
        if ("MENSUAL".equalsIgnoreCase(periodo.getTipo())) {
            response.setHorasExtra(horasExtraPorDia(periodo, trabajador).stream()
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }

        return response;
    }

    /**
     * Calcula (o recalcula) asignación familiar, AFP/ONP y EsSalud de cada trabajador.
     * Los ingresos registrados a mano (horas extra, bonificaciones...) se respetan
     * y entran en la base de cálculo según los indicadores de su concepto.
     */
    /** @return cuántos trabajadores tuvieron el sueldo prorrateado (mes incompleto). */
    private int calcularConceptosAutomaticos(
            PeriodoPlanilla periodo,
            List<Trabajador> trabajadores
    ) {
        int prorrateados = 0;
        // Se usan los valores legales vigentes al cierre del periodo.
        LocalDate fecha = periodo.getFechaFin();
        String regimenLaboral = periodo.getEmpresa().getRegimenLaboral();

        Map<String, ConceptoPlanilla> conceptos = buscarConceptos(CODIGOS_AUTOMATICOS_MENSUAL);
        ConceptoPlanilla conceptoHorasExtra = conceptos.get(CalculadoraHorasExtra.HORAS_EXTRA);
        ConceptoPlanilla conceptoSueldo = conceptos.get(SUELDO_BASICO);
        ConceptoPlanilla conceptoVacaciones = conceptos.get(REMUNERACION_VACACIONAL);
        CalculadoraHorasExtra.Parametros parametrosHorasExtra = obtenerParametrosHorasExtra(fecha);
        List<PeriodoPlanilla> periodosEmpresa = periodoPlanillaRepository.findByEmpresaId(periodo.getEmpresa().getId());

        for (Trabajador trabajador : trabajadores) {
            List<DetallePlanilla> detalles = detallePlanillaRepository
                    .findByPeriodoPlanillaIdAndTrabajadorId(periodo.getId(), trabajador.getId());

            // 0. Sueldo según días laborados. Sin días en el periodo (ingresó después o cesó antes):
            //    no va en esta planilla y se borra lo que se hubiera calculado antes.
            int dias = calcularDiasLaborados(periodo, trabajador);

            if (dias == 0) {
                guardarLineas(periodo, trabajador, detalles, List.of(), conceptos, CODIGOS_AUTOMATICOS_MENSUAL);
                continue;
            }

            // Los días de vacaciones se pagan como remuneración vacacional, no como sueldo.
            // El total del mes no cambia: sueldo + vacaciones = sueldo de los días contratados.
            List<Vacacion> vacacionesMes = vacacionesEnPeriodo(periodo, trabajador);
            int diasVacaciones = Math.min(dias, diasEnPeriodo(vacacionesMes, periodo, trabajador));
            BigDecimal sueldoDelMes = sueldoProrrateado(trabajador.getSueldoBase(), dias);
            BigDecimal sueldoVacaciones = diasVacaciones == 0 ? BigDecimal.ZERO
                    : sueldoProrrateado(trabajador.getSueldoBase(), diasVacaciones).min(sueldoDelMes);
            BigDecimal sueldo = sueldoDelMes.subtract(sueldoVacaciones);

            // Las vacaciones y la indemnización vacacional incluyen el promedio de variables
            // de los 6 meses anteriores (solo se consulta si hace falta).
            List<SaldoVacaciones.Vencimiento> vencimientos =
                    trabajador.getFechaCese() == null || trabajador.getFechaCese().isAfter(periodo.getFechaFin())
                            ? vencimientosEn(periodo, trabajador, regimenLaboral) : List.of();
            RemuneracionVariable.Promedio variables = diasVacaciones > 0 || !vencimientos.isEmpty()
                    ? promedioSeisMesesAntes(trabajador, periodosEmpresa, periodo.getFechaInicio())
                    : RemuneracionVariable.Promedio.CERO;
            BigDecimal remuneracionVacacional = sueldoVacaciones.add(variables.total()
                    .multiply(BigDecimal.valueOf(diasVacaciones))
                    .divide(BigDecimal.valueOf(DIAS_MES), 2, java.math.RoundingMode.HALF_UP));
            int diasTrabajo = dias - diasVacaciones;
            String observacionSueldo = null;

            if (dias < DIAS_MES) {
                prorrateados++;
            }
            if (diasTrabajo < DIAS_MES) {
                observacionSueldo = diasTrabajo + " de " + DIAS_MES + " días";
            }

            ParametrosCalculo parametros = obtenerParametros(trabajador, fecha);
            boolean tieneHijos = Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar());

            // 1. Horas extra desde asistencia. Se calculan primero porque pagan AFP/ONP y EsSalud.
            //    El valor hora sale del sueldo mensual completo, no del prorrateado.
            BigDecimal remuneracionMensual = trabajador.getSueldoBase()
                    .add(calculadoraPlanilla.asignacionFamiliar(regimenLaboral, tieneHijos, parametros));
            CalculadoraHorasExtra.Resultado horasExtra = calculadoraHorasExtra.calcular(
                    remuneracionMensual, horasExtraPorDia(periodo, trabajador), parametrosHorasExtra);
            BigDecimal montoHorasExtra = horasExtra.monto();

            // 2. AFP/ONP, EsSalud y asignación familiar sobre los ingresos + horas extra.
            DatosTrabajadorCalculo datos = new DatosTrabajadorCalculo(
                    regimenLaboral,
                    trabajador.getSistemaPension(),
                    trabajador.getAfp(),
                    trabajador.getTipoComisionAfp(),
                    tieneHijos,
                    sumarIngresosManuales(detalles, ConceptoPlanilla::getAfectaAfpOnp)
                            .add(afecto(conceptoSueldo.getAfectaAfpOnp(), sueldo))
                            .add(afecto(conceptoVacaciones.getAfectaAfpOnp(), remuneracionVacacional))
                            .add(afecto(conceptoHorasExtra.getAfectaAfpOnp(), montoHorasExtra)),
                    sumarIngresosManuales(detalles, ConceptoPlanilla::getAfectaEssalud)
                            .add(afecto(conceptoSueldo.getAfectaEssalud(), sueldo))
                            .add(afecto(conceptoVacaciones.getAfectaEssalud(), remuneracionVacacional))
                            .add(afecto(conceptoHorasExtra.getAfectaEssalud(), montoHorasExtra))
            );

            List<LineaCalculo> lineas = new java.util.ArrayList<>();
            if (sueldo.signum() > 0) {
                lineas.add(new LineaCalculo(SUELDO_BASICO, sueldo, observacionSueldo));
            }
            if (remuneracionVacacional.signum() > 0) {
                lineas.add(new LineaCalculo(REMUNERACION_VACACIONAL, remuneracionVacacional,
                        descripcionVacaciones(diasVacaciones, vacacionesMes)
                                + (variables.total().signum() > 0 ? "\nincluye prom. " + variables.detalle() : "")));
            }
            if (montoHorasExtra.signum() > 0) {
                lineas.add(new LineaCalculo(CalculadoraHorasExtra.HORAS_EXTRA, montoHorasExtra,
                        descripcionHorasExtra(horasExtra, parametrosHorasExtra)));
            }
            // 3. Indemnización vacacional de los años que vencieron en este mes (no paga aportes).
            //    Si cesa dentro de este mes o antes, la paga la liquidación.
            LineaCalculo indemnizacion = IndemnizacionVacacional.linea(vencimientos,
                    remuneracionMensual.add(variables.total()));
            if (indemnizacion != null) {
                lineas.add(indemnizacion);
            }
            lineas.addAll(calculadoraPlanilla.calcular(datos, parametros));

            // 4. Retención de renta de quinta categoría sobre todo lo afecto del mes.
            BigDecimal afectoMes = sumarIngresosManuales(detalles, ConceptoPlanilla::getAfectaQuinta)
                    .add(sumarAfectoQuinta(lineas, conceptos));
            BigDecimal ordinarioMes = sueldo.add(sueldoVacaciones).add(lineas.stream()
                    .filter(l -> CalculadoraPlanilla.ASIGNACION_FAMILIAR.equals(l.conceptoCodigo()))
                    .map(LineaCalculo::monto).reduce(BigDecimal.ZERO, BigDecimal::add));
            LineaCalculo quinta = rentaQuinta(periodo, trabajador, periodosEmpresa, remuneracionMensual,
                    ordinarioMes.min(afectoMes), afectoMes.subtract(ordinarioMes).max(BigDecimal.ZERO));
            if (quinta != null) {
                lineas.add(quinta);
            }

            guardarLineas(periodo, trabajador, detalles, lineas, conceptos, CODIGOS_AUTOMATICOS_MENSUAL);
        }

        return prorrateados;
    }

    /** Días trabajados (sin vacaciones) y horas extra de un trabajador en una planilla mensual (para PLAME). */
    public record JornadaMes(int diasTrabajo, CalculadoraHorasExtra.Resultado horasExtra,
                             CalculadoraHorasExtra.Parametros parametros) {
    }

    @Transactional(readOnly = true)
    public JornadaMes jornadaMes(PeriodoPlanilla periodo, Trabajador trabajador) {
        int dias = calcularDiasLaborados(periodo, trabajador);
        int vacaciones = Math.min(dias, diasEnPeriodo(vacacionesEnPeriodo(periodo, trabajador), periodo, trabajador));
        CalculadoraHorasExtra.Parametros parametros = obtenerParametrosHorasExtra(periodo.getFechaFin());
        BigDecimal remuneracion = trabajador.getSueldoBase().add(calculadoraPlanilla.asignacionFamiliar(
                periodo.getEmpresa().getRegimenLaboral(),
                Boolean.TRUE.equals(trabajador.getTieneAsignacionFamiliar()),
                obtenerParametros(trabajador, periodo.getFechaFin())));
        return new JornadaMes(dias - vacaciones,
                calculadoraHorasExtra.calcular(remuneracion, horasExtraPorDia(periodo, trabajador), parametros),
                parametros);
    }

    /** Periodos que no son mensuales ni gratificación: solo se crea el sueldo básico si falta. */
    private int crearSueldosFaltantes(PeriodoPlanilla periodo, List<Trabajador> trabajadores) {
        ConceptoPlanilla sueldoBasico = conceptoPlanillaRepository.findByCodigo(SUELDO_BASICO)
                .orElseThrow(() -> new ResourceNotFoundException("Concepto SUELDO_BASICO no encontrado"));

        int creados = 0;

        for (Trabajador trabajador : trabajadores) {
            boolean yaExiste = detallePlanillaRepository
                    .existsByPeriodoPlanillaIdAndTrabajadorIdAndConceptoPlanillaId(
                            periodo.getId(), trabajador.getId(), sueldoBasico.getId());

            if (!yaExiste) {
                DetallePlanilla detalle = new DetallePlanilla();
                detalle.setPeriodoPlanilla(periodo);
                detalle.setTrabajador(trabajador);
                detalle.setConceptoPlanilla(sueldoBasico);
                detalle.setTipo(sueldoBasico.getTipo());
                detalle.setMonto(trabajador.getSueldoBase());
                detalle.setObservacion("Generado automáticamente desde sueldo base del trabajador");
                detallePlanillaRepository.save(detalle);
                creados++;
            }
        }

        return creados;
    }

    /**
     * Sueldo del mes según días laborados: sueldo / 30 × días.
     * Mes completo = 30 días, así febrero y los meses de 31 días pagan lo mismo.
     */
    static BigDecimal sueldoProrrateado(BigDecimal sueldoMensual, int diasLaborados) {
        if (diasLaborados >= DIAS_MES) {
            return sueldoMensual;
        }
        return sueldoMensual
                .multiply(BigDecimal.valueOf(diasLaborados))
                .divide(BigDecimal.valueOf(DIAS_MES), 2, java.math.RoundingMode.HALF_UP);
    }

    public static final String DESPIDO_ARBITRARIO = "DESPIDO_ARBITRARIO";
    public static final String PLAZO_FIJO = "PLAZO_FIJO";
    private static final int DIAS_MES = 30;
    private static final String SUELDO_BASICO = "SUELDO_BASICO";
    private static final String REMUNERACION_VACACIONAL = "REMUNERACION_VACACIONAL";
    private static final java.time.format.DateTimeFormatter DIA_MES = java.time.format.DateTimeFormatter.ofPattern("dd/MM");

    private List<Vacacion> vacacionesEnPeriodo(PeriodoPlanilla periodo, Trabajador trabajador) {
        return vacacionRepository.findByTrabajadorIdAndFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(
                trabajador.getId(), periodo.getFechaFin(), periodo.getFechaInicio());
    }

    /** Días de vacaciones dentro del periodo y del tiempo contratado. */
    static int diasEnPeriodo(List<Vacacion> vacaciones, PeriodoPlanilla periodo, Trabajador trabajador) {
        LocalDate desde = periodo.getFechaInicio();
        LocalDate hasta = periodo.getFechaFin();
        if (trabajador.getFechaIngreso() != null && trabajador.getFechaIngreso().isAfter(desde)) {
            desde = trabajador.getFechaIngreso();
        }
        if (trabajador.getFechaCese() != null && trabajador.getFechaCese().isBefore(hasta)) {
            hasta = trabajador.getFechaCese();
        }
        int total = 0;
        for (Vacacion v : vacaciones) {
            LocalDate inicio = v.getFechaInicio().isBefore(desde) ? desde : v.getFechaInicio();
            LocalDate fin = v.getFechaFin().isAfter(hasta) ? hasta : v.getFechaFin();
            if (!fin.isBefore(inicio)) {
                total += (int) ChronoUnit.DAYS.between(inicio, fin) + 1;
            }
        }
        return total;
    }

    /** Planillas mensuales que empiezan entre desde y hasta (inclusive). */
    private static List<PeriodoPlanilla> mensualesEntre(List<PeriodoPlanilla> periodos, LocalDate desde, LocalDate hasta) {
        return periodos.stream()
                .filter(p -> "MENSUAL".equalsIgnoreCase(p.getTipo()))
                .filter(p -> !p.getFechaInicio().isBefore(desde) && !p.getFechaInicio().isAfter(hasta))
                .toList();
    }

    /** Remuneraciones variables pagadas en cada planilla: nombre del concepto → monto de cada mes en que se pagó. */
    private Map<String, List<BigDecimal>> variablesPorMes(Trabajador trabajador, List<PeriodoPlanilla> mensuales) {
        Map<String, List<BigDecimal>> resultado = new java.util.LinkedHashMap<>();
        for (PeriodoPlanilla p : mensuales) {
            Map<String, BigDecimal> mes = new java.util.LinkedHashMap<>();
            for (DetallePlanilla d : detallePlanillaRepository.findByPeriodoPlanillaIdAndTrabajadorId(p.getId(), trabajador.getId())) {
                ConceptoPlanilla c = d.getConceptoPlanilla();
                if (Boolean.TRUE.equals(c.getEsVariable()) && "INGRESO".equals(c.getTipo())) {
                    mes.merge(c.getNombre(), d.getMonto(), BigDecimal::add);
                }
            }
            mes.forEach((nombre, monto) -> resultado.computeIfAbsent(nombre, k -> new java.util.ArrayList<>()).add(monto));
        }
        return resultado;
    }

    /** Promedio de variables de los 6 meses calendario anteriores al mes de la fecha. */
    private RemuneracionVariable.Promedio promedioSeisMesesAntes(
            Trabajador trabajador, List<PeriodoPlanilla> periodosEmpresa, LocalDate fecha) {
        LocalDate inicioMes = fecha.withDayOfMonth(1);
        return RemuneracionVariable.promedio(variablesPorMes(trabajador,
                mensualesEntre(periodosEmpresa, inicioMes.minusMonths(6), inicioMes.minusDays(1))));
    }

    /** Años de servicio cuyo plazo para gozar vacaciones venció dentro del periodo. */
    private List<SaldoVacaciones.Vencimiento> vencimientosEn(
            PeriodoPlanilla periodo, Trabajador trabajador, String regimenLaboral) {
        return SaldoVacaciones.vencimientos(regimenLaboral, trabajador.getFechaIngreso(), periodo.getFechaFin(),
                        vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajador.getId()))
                .stream()
                .filter(v -> dentroDe(v.fechaVencimiento(), periodo))
                .toList();
    }

    private static String descripcionVacaciones(int dias, List<Vacacion> vacaciones) {
        String rangos = vacaciones.stream()
                .map(v -> v.getFechaInicio().format(DIA_MES) + " – " + v.getFechaFin().format(DIA_MES))
                .collect(Collectors.joining(", "));
        return dias + (dias == 1 ? " día de vacaciones (" : " días de vacaciones (") + rangos + ")";
    }

    /** Conceptos que el sistema recalcula en cada planilla mensual (los manuales no se tocan). */
    private static final Set<String> CODIGOS_AUTOMATICOS_MENSUAL;

    static {
        Set<String> codigos = new HashSet<>(CalculadoraPlanilla.CONCEPTOS_AUTOMATICOS);
        codigos.add(CalculadoraHorasExtra.HORAS_EXTRA);
        codigos.add(SUELDO_BASICO);
        codigos.add(REMUNERACION_VACACIONAL);
        codigos.add(IndemnizacionVacacional.CODIGO);
        codigos.add(RentaQuinta.CODIGO);
        CODIGOS_AUTOMATICOS_MENSUAL = Set.copyOf(codigos);
    }

    private static BigDecimal sumarAfectoQuinta(List<LineaCalculo> lineas, Map<String, ConceptoPlanilla> conceptos) {
        return lineas.stream()
                .filter(l -> {
                    ConceptoPlanilla c = conceptos.get(l.conceptoCodigo());
                    return "INGRESO".equals(c.getTipo()) && Boolean.TRUE.equals(c.getAfectaQuinta());
                })
                .map(LineaCalculo::monto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal afectoQuinta(List<DetallePlanilla> detalles) {
        return detalles.stream()
                .filter(d -> "INGRESO".equals(d.getTipo()))
                .filter(d -> Boolean.TRUE.equals(d.getConceptoPlanilla().getAfectaQuinta()))
                .map(DetallePlanilla::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal montoCodigo(List<DetallePlanilla> detalles, String codigo) {
        return detalles.stream()
                .filter(d -> codigo.equals(d.getConceptoPlanilla().getCodigo()))
                .map(DetallePlanilla::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Retención de quinta del mes. Usa las planillas mensuales anteriores del mismo año (lo percibido
     * y lo retenido) y las gratificaciones: pagadas (planilla de gratificación de julio o diciembre ya
     * en su mes de pago) o proyectadas. La bonificación extraordinaria se trata como extraordinaria
     * en su mes de pago, por eso no se proyecta.
     */
    private LineaCalculo rentaQuinta(PeriodoPlanilla periodo, Trabajador trabajador,
                                     List<PeriodoPlanilla> periodosEmpresa, BigDecimal remuneracionFija,
                                     BigDecimal ordinarioMes, BigDecimal extraordinarioMes) {
        LocalDate fin = periodo.getFechaFin();
        int anio = fin.getYear();
        int mes = fin.getMonthValue();
        BigDecimal percibido = BigDecimal.ZERO;
        BigDecimal extraordinario = extraordinarioMes;
        Map<Integer, BigDecimal> retenciones = new java.util.HashMap<>();

        for (PeriodoPlanilla p : periodosEmpresa) {
            if (!"MENSUAL".equalsIgnoreCase(p.getTipo()) || p.getFechaFin().getYear() != anio
                    || !p.getFechaFin().isBefore(periodo.getFechaInicio())) {
                continue;
            }
            List<DetallePlanilla> det = detallePlanillaRepository
                    .findByPeriodoPlanillaIdAndTrabajadorId(p.getId(), trabajador.getId());
            percibido = percibido.add(afectoQuinta(det));
            retenciones.merge(p.getFechaFin().getMonthValue(), montoCodigo(det, RentaQuinta.CODIGO), BigDecimal::add);
        }

        String regimen = periodo.getEmpresa().getRegimenLaboral();
        BigDecimal pendientes = BigDecimal.ZERO;
        for (int mesFinSemestre : new int[]{6, 12}) {
            int mesPago = mesFinSemestre == 6 ? 7 : 12;
            Optional<PeriodoPlanilla> grati = periodosEmpresa.stream()
                    .filter(p -> TIPO_GRATIFICACION.equalsIgnoreCase(p.getTipo()))
                    .filter(p -> p.getFechaFin().getYear() == anio && p.getFechaFin().getMonthValue() == mesFinSemestre)
                    .findFirst();
            if (grati.isPresent() && mesPago <= mes) {
                List<DetallePlanilla> det = detallePlanillaRepository
                        .findByPeriodoPlanillaIdAndTrabajadorId(grati.get().getId(), trabajador.getId());
                BigDecimal afecto = afectoQuinta(det);
                if (mesPago == mes) {
                    BigDecimal bono = montoCodigo(det, CalculadoraGratificacion.BONIFICACION_EXTRAORDINARIA);
                    extraordinario = extraordinario.add(bono);
                    afecto = afecto.subtract(bono);
                }
                percibido = percibido.add(afecto);
            } else if (!"MICRO_EMPRESA".equals(regimen)) {
                int meses = mesesEnSemestre(trabajador.getFechaIngreso(), anio, mesFinSemestre);
                BigDecimal monto = remuneracionFija.multiply(BigDecimal.valueOf(meses))
                        .divide(BigDecimal.valueOf("PEQUENA_EMPRESA".equals(regimen) ? 12 : 6), 2,
                                java.math.RoundingMode.HALF_UP);
                pendientes = pendientes.add(monto);
            }
        }

        return RentaQuinta.calcular(new RentaQuinta.Datos(mes,
                parametroLegalService.obtenerValor(ParametroLegalService.UIT, fin),
                remuneracionFija, ordinarioMes, extraordinario, percibido, pendientes, retenciones));
    }

    /** Meses completos del semestre (que termina en mesFin) desde el ingreso: 0 a 6. */
    static int mesesEnSemestre(LocalDate ingreso, int anio, int mesFin) {
        LocalDate inicio = LocalDate.of(anio, mesFin - 5, 1);
        if (!ingreso.isAfter(inicio)) {
            return 6;
        }
        if (ingreso.getYear() != anio) {
            return 0;
        }
        int meses = mesFin - ingreso.getMonthValue() + (ingreso.getDayOfMonth() == 1 ? 1 : 0);
        return Math.max(0, Math.min(6, meses));
    }

    private static BigDecimal afecto(Boolean afecta, BigDecimal monto) {
        return Boolean.TRUE.equals(afecta) ? monto : BigDecimal.ZERO;
    }

    /** Horas extra de cada día del periodo, solo dentro del tiempo en que el trabajador estuvo contratado. */
    private List<BigDecimal> horasExtraPorDia(PeriodoPlanilla periodo, Trabajador trabajador) {
        return asistenciaRepository
                .findByTrabajadorIdAndFechaBetweenOrderByFechaDesc(
                        trabajador.getId(), periodo.getFechaInicio(), periodo.getFechaFin())
                .stream()
                .filter(a -> trabajador.getFechaIngreso() == null || !a.getFecha().isBefore(trabajador.getFechaIngreso()))
                .filter(a -> trabajador.getFechaCese() == null || !a.getFecha().isAfter(trabajador.getFechaCese()))
                .map(Asistencia::getHorasExtra)
                .filter(Objects::nonNull)
                .filter(h -> h.signum() > 0)
                .toList();
    }

    static String descripcionHorasExtra(CalculadoraHorasExtra.Resultado r, CalculadoraHorasExtra.Parametros p) {
        StringBuilder texto = new StringBuilder();
        if (r.horasTramo1().signum() > 0) {
            texto.append(numero(r.horasTramo1())).append(" h al ").append(numero(p.sobretasaPrimerTramo())).append("%");
        }
        if (r.horasTramo2().signum() > 0) {
            if (texto.length() > 0) {
                texto.append(" + ");
            }
            texto.append(numero(r.horasTramo2())).append(" h al ").append(numero(p.sobretasaSegundoTramo())).append("%");
        }
        return texto.toString();
    }

    private static String numero(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString();
    }

    private CalculadoraHorasExtra.Parametros obtenerParametrosHorasExtra(LocalDate fecha) {
        return new CalculadoraHorasExtra.Parametros(
                parametroLegalService.obtenerValor(ParametroLegalService.HORAS_EXTRA_SOBRETASA_PRIMER_TRAMO, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.HORAS_EXTRA_SOBRETASA_SEGUNDO_TRAMO, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.HORAS_EXTRA_HORAS_PRIMER_TRAMO, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.JORNADA_DIARIA_HORAS, fecha)
        );
    }

    /**
     * Días del periodo mensual en que el trabajador estuvo contratado.
     * Mes completo = 30 días (criterio usual de planillas en Perú).
     * Si ingresó o cesó dentro del mes, se cuentan los días calendario.
     */
    static Integer calcularDiasLaborados(PeriodoPlanilla periodo, Trabajador trabajador) {
        if (!"MENSUAL".equalsIgnoreCase(periodo.getTipo())) {
            return null;
        }

        LocalDate desde = periodo.getFechaInicio();
        LocalDate hasta = periodo.getFechaFin();

        if (trabajador.getFechaIngreso() != null && trabajador.getFechaIngreso().isAfter(desde)) {
            desde = trabajador.getFechaIngreso();
        }
        if (trabajador.getFechaCese() != null && trabajador.getFechaCese().isBefore(hasta)) {
            hasta = trabajador.getFechaCese();
        }
        if (desde.isAfter(hasta)) {
            return 0;
        }

        boolean mesCompleto = desde.equals(periodo.getFechaInicio()) && hasta.equals(periodo.getFechaFin());

        return mesCompleto ? 30 : (int) ChronoUnit.DAYS.between(desde, hasta) + 1;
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
                case SUELDO_BASICO -> "El sueldo básico se toma de la ficha del trabajador y los días laborados.";
                case REMUNERACION_VACACIONAL -> "Las vacaciones se pagan desde el registro de vacaciones del trabajador.";
                case IndemnizacionVacacional.CODIGO -> "La indemnización vacacional se calcula desde el registro de vacaciones.";
                default -> "Este concepto se calcula automáticamente al generar la planilla.";
            };
            throw new BusinessException(detalle);
        }
        // Gratificación, CTS y liquidación no recalculan aportes sobre ingresos manuales.
        if (!"MENSUAL".equalsIgnoreCase(periodo.getTipo()) && "INGRESO".equals(concepto.getTipo())) {
            throw new BusinessException("Los ingresos manuales solo se registran en la planilla mensual; aquí solo descuentos");
        }
    }

    /**
     * Tras agregar, cambiar o quitar un concepto manual en una planilla mensual ya calculada,
     * recalcula AFP/ONP y EsSalud del trabajador para que la boleta quede al día.
     */
    private void recalcularTrabajador(PeriodoPlanilla periodo, Trabajador trabajador) {
        if (!"MENSUAL".equalsIgnoreCase(periodo.getTipo())) {
            return;
        }
        boolean calculada = detallePlanillaRepository
                .findByPeriodoPlanillaIdAndTrabajadorId(periodo.getId(), trabajador.getId()).stream()
                .anyMatch(d -> CODIGOS_AUTOMATICOS_MENSUAL.contains(d.getConceptoPlanilla().getCodigo()));
        if (calculada) {
            calcularConceptosAutomaticos(periodo, List.of(trabajador));
        }
    }

    private Map<String, ConceptoPlanilla> buscarConceptos(Set<String> codigos) {
        return codigos.stream()
                .collect(Collectors.toMap(
                        Function.identity(),
                        codigo -> conceptoPlanillaRepository.findByCodigo(codigo)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                        "Concepto " + codigo + " no encontrado"))
                ));
    }

    private BigDecimal sumarIngresosManuales(
            List<DetallePlanilla> detalles,
            Function<ConceptoPlanilla, Boolean> afecta
    ) {
        return detalles.stream()
                .filter(detalle -> "INGRESO".equals(detalle.getTipo()))
                .filter(detalle -> !CODIGOS_AUTOMATICOS_MENSUAL
                        .contains(detalle.getConceptoPlanilla().getCodigo()))
                .filter(detalle -> Boolean.TRUE.equals(afecta.apply(detalle.getConceptoPlanilla())))
                .map(DetallePlanilla::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private ParametrosCalculo obtenerParametros(Trabajador trabajador, LocalDate fecha) {
        BigDecimal comisionAfp = BigDecimal.ZERO;

        if ("AFP".equals(trabajador.getSistemaPension())) {
            String codigoComision = "MIXTA".equals(trabajador.getTipoComisionAfp())
                    ? ParametroLegalService.AFP_COMISION_MIXTA_FLUJO
                    : ParametroLegalService.AFP_COMISION_FLUJO_PREFIJO + trabajador.getAfp();

            comisionAfp = parametroLegalService.obtenerValor(codigoComision, fecha);
        }

        return new ParametrosCalculo(
                parametroLegalService.obtenerValor(ParametroLegalService.RMV, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.ASIGNACION_FAMILIAR_PORCENTAJE, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.ONP_TASA, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.ESSALUD_TASA, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.AFP_APORTE_OBLIGATORIO, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.AFP_PRIMA_SEGURO, fecha),
                parametroLegalService.obtenerValor(ParametroLegalService.AFP_REMUNERACION_MAXIMA_ASEGURABLE, fecha),
                comisionAfp
        );
    }

    /** Crea o actualiza las líneas calculadas y borra las automáticas que ya no aplican (p. ej. pasó de ONP a AFP). */
    private void guardarLineas(
            PeriodoPlanilla periodo,
            Trabajador trabajador,
            List<DetallePlanilla> detallesActuales,
            List<LineaCalculo> lineas,
            Map<String, ConceptoPlanilla> conceptos,
            Set<String> codigosAutomaticos
    ) {
        Set<String> codigosCalculados = lineas.stream()
                .map(LineaCalculo::conceptoCodigo)
                .collect(Collectors.toSet());

        for (DetallePlanilla detalle : detallesActuales) {
            String codigo = detalle.getConceptoPlanilla().getCodigo();

            if (codigosAutomaticos.contains(codigo) && !codigosCalculados.contains(codigo)) {
                detallePlanillaRepository.delete(detalle);
            }
        }

        for (LineaCalculo linea : lineas) {
            ConceptoPlanilla concepto = conceptos.get(linea.conceptoCodigo());

            Optional<DetallePlanilla> existente = detallesActuales.stream()
                    .filter(detalle -> detalle.getConceptoPlanilla().getId().equals(concepto.getId()))
                    .findFirst();

            DetallePlanilla detalle = existente.orElseGet(DetallePlanilla::new);
            detalle.setPeriodoPlanilla(periodo);
            detalle.setTrabajador(trabajador);
            detalle.setConceptoPlanilla(concepto);
            detalle.setTipo(concepto.getTipo());
            detalle.setMonto(linea.monto());
            detalle.setObservacion(linea.observacion() != null ? linea.observacion() : "Calculado automáticamente");

            detallePlanillaRepository.save(detalle);
        }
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

    private BoletaPagoDetalleDTO convertirABoletaDetalle(DetallePlanilla detalle) {
        BoletaPagoDetalleDTO response = new BoletaPagoDetalleDTO();

        response.setDetalleId(detalle.getId());

        response.setConceptoPlanillaId(detalle.getConceptoPlanilla().getId());
        response.setConceptoCodigo(detalle.getConceptoPlanilla().getCodigo());
        response.setConceptoNombre(detalle.getConceptoPlanilla().getNombre());

        response.setTipo(detalle.getTipo());
        response.setMonto(detalle.getMonto());

        response.setObservacion(detalle.getObservacion());

        return response;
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