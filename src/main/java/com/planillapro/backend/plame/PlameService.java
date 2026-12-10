package com.planillapro.backend.plame;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.concepto.ConceptoPlanilla;
import com.planillapro.backend.declaracion.ArchivoZip;
import com.planillapro.backend.declaracion.PlanillasDelMes;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.DetallePlanilla;
import com.planillapro.backend.planilla.DetallePlanillaRepository;
import com.planillapro.backend.planilla.DetallePlanillaService;
import com.planillapro.backend.planilla.calculo.CalculadoraGratificacion;
import com.planillapro.backend.planilla.calculo.CalculadoraHorasExtra;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;

/**
 * Exporta un mes a los archivos de importación del PDT PLAME (.rem y .jor).
 * Las planillas incluidas las decide {@link PlanillasDelMes}.
 */
@Service
public class PlameService {

    private static final String HORAS_EXTRA_35 = "0106";

    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final DetallePlanillaRepository detallePlanillaRepository;
    private final DetallePlanillaService detallePlanillaService;
    private final AuthenticatedUserService authenticatedUserService;
    private final PlanillasDelMes planillasDelMes;

    public PlameService(PeriodoPlanillaRepository periodoPlanillaRepository,
                        DetallePlanillaRepository detallePlanillaRepository,
                        DetallePlanillaService detallePlanillaService,
                        AuthenticatedUserService authenticatedUserService,
                        PlanillasDelMes planillasDelMes) {
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.detallePlanillaService = detallePlanillaService;
        this.authenticatedUserService = authenticatedUserService;
        this.planillasDelMes = planillasDelMes;
    }

    private record Exportacion(String rem, String jor, PlameResumenDTO resumen) {
    }

    @Transactional(readOnly = true)
    public PlameResumenDTO resumen(Long periodoId) {
        return exportar(periodoId).resumen();
    }

    @Transactional(readOnly = true)
    public byte[] zip(Long periodoId) {
        Exportacion e = exportar(periodoId);
        Map<String, String> archivos = new LinkedHashMap<>();
        archivos.put(e.resumen().archivos().get(0), e.rem());
        archivos.put(e.resumen().archivos().get(1), e.jor());
        return ArchivoZip.crear(archivos);
    }

    public String nombreZip(Long periodoId) {
        return resumen(periodoId).archivoZip();
    }

    private Exportacion exportar(Long periodoId) {
        PeriodoPlanilla mensual = periodoPlanillaRepository.findById(periodoId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo no encontrado"));
        Empresa empresa = mensual.getEmpresa();
        authenticatedUserService.validarAccesoEmpresa(empresa.getId());
        if (!"MENSUAL".equalsIgnoreCase(mensual.getTipo())) {
            throw new BusinessException("PLAME se exporta desde la planilla mensual del mes");
        }
        String ruc = empresa.getRuc() == null ? "" : empresa.getRuc().trim();
        if (!ruc.matches("\\d{11}")) {
            throw new BusinessException("El RUC de la empresa debe tener 11 dígitos");
        }
        YearMonth mes = YearMonth.from(mensual.getFechaFin());

        List<PeriodoPlanilla> incluidos = planillasDelMes.pagadasEn(empresa.getId(), mes);

        Set<String> advertencias = new LinkedHashSet<>(PlanillasDelMes.abiertas(incluidos));
        List<ArchivoPlame.LineaRem> lineasRem = new ArrayList<>();
        List<ArchivoPlame.LineaJor> lineasJor = new ArrayList<>();
        Set<Long> trabajadores = new LinkedHashSet<>();

        for (PeriodoPlanilla p : incluidos) {
            boolean esMensual = "MENSUAL".equalsIgnoreCase(p.getTipo());
            boolean esLiquidacion = "LIQUIDACION".equalsIgnoreCase(p.getTipo());
            List<DetallePlanilla> detalles = detallePlanillaRepository.findByPeriodoPlanillaId(p.getId());
            Set<Long> conJornada = new LinkedHashSet<>();

            for (DetallePlanilla d : detalles) {
                Trabajador t = d.getTrabajador();
                ConceptoPlanilla c = d.getConceptoPlanilla();
                String tipoDoc = ArchivoPlame.tipoDocumento(t.getTipoDocumento());
                if (tipoDoc == null) {
                    advertencias.add(t.getNombres() + " " + t.getApellidos() + ": el tipo de documento \""
                            + t.getTipoDocumento() + "\" no se puede declarar en PLAME; no se exportó.");
                    continue;
                }
                if (c.getCodigoPlame() == null) {
                    advertencias.add("El concepto \"" + c.getNombre() + "\" no tiene código PLAME; no se exportó.");
                    continue;
                }
                trabajadores.add(t.getId());
                String doc = t.getNumeroDocumento().trim();

                if (esMensual && "HORAS_EXTRA".equals(c.getCodigo())) {
                    lineasRem.addAll(horasExtra(p, t, tipoDoc, doc, d.getMonto()));
                    continue;
                }
                String codigo = c.getCodigoPlame();
                if (esLiquidacion && CalculadoraGratificacion.BONIFICACION_EXTRAORDINARIA.equals(c.getCodigo())) {
                    codigo = "0313"; // bonificación extraordinaria proporcional (por cese)
                }
                if ("INDEMNIZACION_DESPIDO".equals(c.getCodigo()) && "PLAZO_FIJO".equals(t.getTipoContrato())) {
                    codigo = "0503"; // resolución arbitraria de contrato sujeto a modalidad
                }
                lineasRem.add(new ArchivoPlame.LineaRem(tipoDoc, doc, codigo, d.getMonto()));

                if (esMensual && conJornada.add(t.getId())) {
                    DetallePlanillaService.JornadaMes jornada = detallePlanillaService.jornadaMes(p, t);
                    int ordinarios = BigDecimal.valueOf(jornada.diasTrabajo())
                            .multiply(jornada.parametros().jornadaDiariaHoras())
                            .multiply(BigDecimal.valueOf(60)).intValue();
                    int extra = jornada.horasExtra().totalHoras().multiply(BigDecimal.valueOf(60))
                            .setScale(0, RoundingMode.HALF_UP).intValue();
                    lineasJor.add(new ArchivoPlame.LineaJor(tipoDoc, doc, ordinarios, extra));
                }
            }
        }

        List<ArchivoPlame.LineaRem> agrupadas = ArchivoPlame.agrupar(lineasRem);
        String rem = ArchivoPlame.rem(lineasRem);
        String jor = ArchivoPlame.jor(lineasJor);
        String nombreRem = ArchivoPlame.nombre(ruc, mes.getYear(), mes.getMonthValue(), "rem");
        String nombreJor = ArchivoPlame.nombre(ruc, mes.getYear(), mes.getMonthValue(), "jor");

        PlameResumenDTO resumen = new PlameResumenDTO(
                mensual.getNombre(),
                ArchivoPlame.nombre(ruc, mes.getYear(), mes.getMonthValue(), "zip"),
                List.of(nombreRem, nombreJor),
                incluidos.stream().map(PeriodoPlanilla::getNombre).toList(),
                trabajadores.size(),
                agrupadas.size(),
                lineasJor.size(),
                List.copyOf(advertencias));
        return new Exportacion(rem, jor, resumen);
    }

    /** Horas extra: las dos primeras horas de cada día van al 25 % (0105) y el resto al 35 % (0106). */
    private List<ArchivoPlame.LineaRem> horasExtra(PeriodoPlanilla p, Trabajador t, String tipoDoc, String doc,
                                                   BigDecimal monto) {
        DetallePlanillaService.JornadaMes jornada = detallePlanillaService.jornadaMes(p, t);
        CalculadoraHorasExtra.Resultado r = jornada.horasExtra();
        BigDecimal primerTramo = r.horasTramo1()
                .multiply(BigDecimal.ONE.add(jornada.parametros().sobretasaPrimerTramo().movePointLeft(2)))
                .multiply(r.valorHora())
                .setScale(2, RoundingMode.HALF_UP)
                .min(monto);
        if (r.horasTramo2().signum() == 0) {
            primerTramo = monto;
        }
        return List.of(
                new ArchivoPlame.LineaRem(tipoDoc, doc, "0105", primerTramo),
                new ArchivoPlame.LineaRem(tipoDoc, doc, HORAS_EXTRA_35, monto.subtract(primerTramo)));
    }

}
