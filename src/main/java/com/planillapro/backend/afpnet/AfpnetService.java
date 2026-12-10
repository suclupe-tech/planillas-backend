package com.planillapro.backend.afpnet;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.declaracion.PlanillasDelMes;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.DetallePlanillaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;

/**
 * Archivo de la planilla de aportes a las AFP de un mes. Junta las planillas pagadas en el mes
 * ({@link PlanillasDelMes}), calcula lo declarable ({@link DeclaracionAfp}) y le da el formato
 * de AFPnet ({@link ArchivoAfpnet}).
 */
@Service
@Transactional(readOnly = true)
public class AfpnetService {

    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final DetallePlanillaRepository detallePlanillaRepository;
    private final PlanillasDelMes planillasDelMes;
    private final AuthenticatedUserService authenticatedUserService;

    public AfpnetService(PeriodoPlanillaRepository periodoPlanillaRepository,
                         DetallePlanillaRepository detallePlanillaRepository,
                         PlanillasDelMes planillasDelMes,
                         AuthenticatedUserService authenticatedUserService) {
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.planillasDelMes = planillasDelMes;
        this.authenticatedUserService = authenticatedUserService;
    }

    record Exportacion(AfpnetResumenDTO resumen, String texto) {
    }

    public AfpnetResumenDTO resumen(Long periodoId) {
        return exportar(periodoId).resumen();
    }

    public Exportacion archivo(Long periodoId) {
        Exportacion e = exportar(periodoId);
        if (e.resumen().afiliados() == 0) {
            throw new BusinessException("No hay afiliados a AFP que declarar en este mes");
        }
        return e;
    }

    private Exportacion exportar(Long periodoId) {
        PeriodoPlanilla mensual = periodoPlanillaRepository.findById(periodoId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo no encontrado"));
        Empresa empresa = mensual.getEmpresa();
        authenticatedUserService.validarAccesoEmpresa(empresa.getId());
        if (!"MENSUAL".equalsIgnoreCase(mensual.getTipo())) {
            throw new BusinessException("AFPnet se declara desde la planilla mensual del mes");
        }
        YearMonth mes = YearMonth.from(mensual.getFechaFin());
        List<PeriodoPlanilla> incluidos = planillasDelMes.pagadasEn(empresa.getId(), mes);
        List<DetallePlanilla> detalles = incluidos.stream()
                .flatMap(p -> detallePlanillaRepository.findByPeriodoPlanillaId(p.getId()).stream())
                .toList();

        Set<String> advertencias = new LinkedHashSet<>(PlanillasDelMes.abiertas(incluidos));
        List<DeclaracionAfp.Afiliado> declarables = new ArrayList<>();
        Map<String, Acumulado> porAfp = new TreeMap<>();
        for (DeclaracionAfp.Afiliado a : DeclaracionAfp.calcular(detalles, mes)) {
            Trabajador t = a.trabajador();
            String nombre = t.getApellidos() + ", " + t.getNombres() + " (" + t.getNumeroDocumento() + ")";
            List<String> faltan = ArchivoAfpnet.faltantes(t);
            if (!faltan.isEmpty()) {
                advertencias.add(nombre + " no se incluyó: " + String.join(", ", faltan) + ".");
                continue;
            }
            if (t.getCuspp() == null || t.getCuspp().isBlank()) {
                advertencias.add(nombre + " no tiene CUSPP: AFPnet lo buscará por su documento.");
            }
            declarables.add(a);
            porAfp.computeIfAbsent(t.getAfp(), k -> new Acumulado()).sumar(a);
        }

        String ruc = empresa.getRuc() == null ? "" : empresa.getRuc().trim();
        List<AfpnetResumenDTO.PorAfp> resumenAfp = porAfp.entrySet().stream()
                .map(e -> e.getValue().resumen(e.getKey()))
                .toList();
        AfpnetResumenDTO resumen = new AfpnetResumenDTO(
                mensual.getNombre(),
                ArchivoAfpnet.nombre(ruc, mes.getYear(), mes.getMonthValue()),
                incluidos.stream().map(PeriodoPlanilla::getNombre).toList(),
                declarables.size(),
                resumenAfp,
                resumenAfp.stream().map(AfpnetResumenDTO.PorAfp::total).reduce(BigDecimal.ZERO, BigDecimal::add),
                List.copyOf(advertencias));
        return new Exportacion(resumen, ArchivoAfpnet.texto(declarables));
    }

    private static final class Acumulado {
        private int afiliados;
        private BigDecimal remuneracion = BigDecimal.ZERO;
        private BigDecimal aporte = BigDecimal.ZERO;
        private BigDecimal seguro = BigDecimal.ZERO;
        private BigDecimal comision = BigDecimal.ZERO;

        void sumar(DeclaracionAfp.Afiliado a) {
            afiliados++;
            remuneracion = remuneracion.add(a.remuneracionAsegurable());
            aporte = aporte.add(a.aporteObligatorio());
            seguro = seguro.add(a.primaSeguro());
            comision = comision.add(a.comision());
        }

        AfpnetResumenDTO.PorAfp resumen(String afp) {
            return new AfpnetResumenDTO.PorAfp(afp, afiliados, remuneracion, aporte, seguro, comision,
                    aporte.add(seguro).add(comision));
        }
    }
}
