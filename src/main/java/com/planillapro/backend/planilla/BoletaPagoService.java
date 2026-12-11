package com.planillapro.backend.planilla;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion;
import com.planillapro.backend.planilla.calculo.CalculadoraLiquidacion;
import com.planillapro.backend.planilla.dto.BoletaPagoDetalleDTO;
import com.planillapro.backend.planilla.dto.BoletaPagoTrabajadorDTO;
import com.planillapro.backend.planilla.generacion.JornadaLaboral;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/** Arma la boleta de pago de un trabajador a partir de las líneas guardadas de un periodo. */
@Service
public class BoletaPagoService {

    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final TrabajadorRepository trabajadorRepository;
    private final DetallePlanillaRepository detallePlanillaRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final JornadaLaboral jornadaLaboral;

    public BoletaPagoService(PeriodoPlanillaRepository periodoPlanillaRepository,
                             TrabajadorRepository trabajadorRepository,
                             DetallePlanillaRepository detallePlanillaRepository,
                             AuthenticatedUserService authenticatedUserService,
                             JornadaLaboral jornadaLaboral) {
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.authenticatedUserService = authenticatedUserService;
        this.jornadaLaboral = jornadaLaboral;
    }

    public BoletaPagoTrabajadorDTO generarBoletaTrabajador(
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
        response.setDiasLaborados(JornadaLaboral.diasLaborados(periodo, trabajador));
        // Solo en la planilla mensual: es donde se pagan las horas extra.
        if (TipoPlanilla.MENSUAL.equalsIgnoreCase(periodo.getTipo())) {
            response.setHorasExtra(jornadaLaboral.horasExtraPorDia(periodo, trabajador).stream()
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }

        return response;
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
}
