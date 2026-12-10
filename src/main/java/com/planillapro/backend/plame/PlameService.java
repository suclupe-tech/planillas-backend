package com.planillapro.backend.plame;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.concepto.ConceptoPlanilla;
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
 * Un mes declara todo lo pagado en él: la planilla mensual, la gratificación (julio y diciembre),
 * el depósito de CTS (mayo y noviembre) y las liquidaciones de los ceses del mes.
 */
@Service
public class PlameService {

    private static final String HORAS_EXTRA_35 = "0106";

    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final DetallePlanillaRepository detallePlanillaRepository;
    private final DetallePlanillaService detallePlanillaService;
    private final AuthenticatedUserService authenticatedUserService;

    public PlameService(PeriodoPlanillaRepository periodoPlanillaRepository,
                        DetallePlanillaRepository detallePlanillaRepository,
                        DetallePlanillaService detallePlanillaService,
                        AuthenticatedUserService authenticatedUserService) {
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.detallePlanillaRepository = detallePlanillaRepository;
        this.detallePlanillaService = detallePlanillaService;
        this.authenticatedUserService = authenticatedUserService;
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
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            agregar(zip, e.resumen().archivos().get(0), e.rem());
            agregar(zip, e.resumen().archivos().get(1), e.jor());
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el archivo PLAME", ex);
        }
        return bytes.toByteArray();
    }

    public String nombreZip(Long periodoId) {
        return resumen(periodoId).archivoZip();
    }

    private static void agregar(ZipOutputStream zip, String nombre, String contenido) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(contenido.getBytes(StandardCharsets.ISO_8859_1));
        zip.closeEntry();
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

        List<PeriodoPlanilla> incluidos = periodoPlanillaRepository.findByEmpresaId(empresa.getId()).stream()
                .filter(p -> mes.equals(mesDePago(p)))
                .sorted(java.util.Comparator.comparing(PeriodoPlanilla::getFechaFin))
                .toList();

        Set<String> advertencias = new LinkedHashSet<>();
        List<ArchivoPlame.LineaRem> lineasRem = new ArrayList<>();
        List<ArchivoPlame.LineaJor> lineasJor = new ArrayList<>();
        Set<Long> trabajadores = new LinkedHashSet<>();

        for (PeriodoPlanilla p : incluidos) {
            if (!"CERRADO".equalsIgnoreCase(p.getEstado())) {
                advertencias.add("\"" + p.getNombre() + "\" está abierta: ciérrala antes de declarar.");
            }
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

    /** Mes en que se paga (y se declara) cada planilla. */
    static YearMonth mesDePago(PeriodoPlanilla p) {
        YearMonth fin = YearMonth.from(p.getFechaFin());
        return switch (p.getTipo().toUpperCase()) {
            case "MENSUAL", "LIQUIDACION" -> fin;
            case "GRATIFICACION" -> fin.getMonthValue() == 6 ? fin.plusMonths(1) : fin; // julio y diciembre
            case "CTS" -> fin.plusMonths(1);                                              // mayo y noviembre
            default -> null;
        };
    }
}
