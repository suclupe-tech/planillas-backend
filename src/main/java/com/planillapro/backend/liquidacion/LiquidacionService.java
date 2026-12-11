package com.planillapro.backend.liquidacion;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.liquidacion.dto.LiquidacionRequestDTO;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.BoletaPagoService;
import com.planillapro.backend.planilla.DetallePlanillaService;
import com.planillapro.backend.planilla.TipoPlanilla;
import com.planillapro.backend.planilla.generacion.GeneradorLiquidacion;
import com.planillapro.backend.planilla.dto.BoletaPagoTrabajadorDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.vacacion.VacacionRepository;
import com.planillapro.backend.vacacion.VacacionService;

/**
 * Cese de un trabajador: lo da de baja y calcula su liquidación de beneficios sociales.
 * La liquidación es un periodo de planilla de tipo LIQUIDACION con un solo trabajador.
 */
@Service
public class LiquidacionService {

    private final TrabajadorRepository trabajadorRepository;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final LiquidacionCeseRepository liquidacionCeseRepository;
    private final DetallePlanillaService detallePlanillaService;
    private final BoletaPagoService boletaPagoService;
    private final AuthenticatedUserService authenticatedUserService;
    private final VacacionService vacacionService;
    private final VacacionRepository vacacionRepository;

    public LiquidacionService(
            TrabajadorRepository trabajadorRepository,
            PeriodoPlanillaRepository periodoPlanillaRepository,
            LiquidacionCeseRepository liquidacionCeseRepository,
            DetallePlanillaService detallePlanillaService,
            BoletaPagoService boletaPagoService,
            AuthenticatedUserService authenticatedUserService,
            VacacionService vacacionService,
            VacacionRepository vacacionRepository
    ) {
        this.trabajadorRepository = trabajadorRepository;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.liquidacionCeseRepository = liquidacionCeseRepository;
        this.detallePlanillaService = detallePlanillaService;
        this.boletaPagoService = boletaPagoService;
        this.authenticatedUserService = authenticatedUserService;
        this.vacacionService = vacacionService;
        this.vacacionRepository = vacacionRepository;
    }

    @Transactional
    public BoletaPagoTrabajadorDTO liquidar(Long trabajadorId, LiquidacionRequestDTO request) {
        Trabajador trabajador = trabajadorRepository.findById(trabajadorId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(trabajador.getEmpresa().getId());

        if (!"ACTIVO".equals(trabajador.getEstado())) {
            throw new BusinessException("El trabajador ya no está activo");
        }
        if (trabajador.getFechaIngreso() == null) {
            throw new BusinessException("Registra la fecha de ingreso del trabajador antes de liquidarlo");
        }
        if (request.getFechaCese().isBefore(trabajador.getFechaIngreso())) {
            throw new BusinessException("La fecha de cese no puede ser anterior a la fecha de ingreso");
        }

        boolean despidoArbitrario = GeneradorLiquidacion.DESPIDO_ARBITRARIO.equals(request.getMotivoCese());
        boolean plazoFijo = GeneradorLiquidacion.PLAZO_FIJO.equals(trabajador.getTipoContrato());
        if (despidoArbitrario && plazoFijo && "GENERAL".equals(trabajador.getEmpresa().getRegimenLaboral())) {
            if (request.getFechaFinContrato() == null) {
                throw new BusinessException("Indica la fecha de fin del contrato a plazo fijo para calcular la indemnización");
            }
            if (!request.getFechaFinContrato().isAfter(request.getFechaCese())) {
                throw new BusinessException("El fin del contrato debe ser posterior a la fecha de cese");
            }
        }

        trabajador.setEstado("INACTIVO");
        trabajador.setFechaCese(request.getFechaCese());
        trabajador.setMotivoCese(request.getMotivoCese());
        trabajadorRepository.save(trabajador);

        PeriodoPlanilla periodo = new PeriodoPlanilla();
        periodo.setEmpresa(trabajador.getEmpresa());
        periodo.setTrabajador(trabajador);
        periodo.setTipo(TipoPlanilla.LIQUIDACION);
        periodo.setNombre(recortar("Liquidación " + trabajador.getApellidos() + ", " + trabajador.getNombres(), 120));
        periodo.setFechaInicio(trabajador.getFechaIngreso());
        periodo.setFechaFin(request.getFechaCese());
        periodo = periodoPlanillaRepository.save(periodo);

        LiquidacionCese liquidacion = new LiquidacionCese();
        liquidacion.setPeriodoPlanilla(periodo);
        liquidacion.setTrabajador(trabajador);
        liquidacion.setFechaCese(request.getFechaCese());
        liquidacion.setMotivoCese(request.getMotivoCese());
        liquidacion.setFechaFinContrato(despidoArbitrario && plazoFijo ? request.getFechaFinContrato() : null);
        liquidacion.setDiasVacacionesPendientes(request.getDiasVacacionesPendientes() != null
                ? request.getDiasVacacionesPendientes()
                : BigDecimal.valueOf(Math.max(0, vacacionService.saldo(
                        trabajador,
                        request.getFechaCese(),
                        vacacionRepository.findByTrabajadorIdOrderByFechaInicioAsc(trabajadorId)).pendientes())));
        liquidacionCeseRepository.save(liquidacion);

        detallePlanillaService.generarPlanillaPeriodo(periodo.getId());

        return boletaPagoService.generarBoletaTrabajador(periodo.getId(), trabajadorId);
    }

    private static String recortar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max);
    }
}
