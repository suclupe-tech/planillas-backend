package com.planillapro.backend.planilla;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.planilla.dto.BoletaPagoDetalleDTO;
import com.planillapro.backend.planilla.dto.BoletaPagoTrabajadorDTO;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.shared.util.MontoEnLetras;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Boleta de pago en PDF.
 *
 * Contenido (D.S. 001-98-TR): datos del empleador y del trabajador, periodo,
 * días laborados, detalle de ingresos, descuentos y aportes del empleador,
 * neto a pagar y firmas.
 *
 * Formatos:
 * - DIGITAL: una copia, para enviar por correo o WhatsApp.
 * - DUPLICADO: dos páginas (original para el trabajador y copia para el empleador),
 *   para imprimir y que el trabajador firme la copia que se queda la empresa.
 */
@Service
public class BoletaPagoPdfService {

    public static final String FORMATO_DIGITAL = "DIGITAL";
    public static final String FORMATO_DUPLICADO = "DUPLICADO";

    private static final Logger log = LoggerFactory.getLogger(BoletaPagoPdfService.class);

    private static final Color AZUL = new Color(30, 58, 138);
    private static final Color AZUL_CLARO = new Color(239, 246, 255);
    private static final Color GRIS_BORDE = new Color(209, 213, 219);
    private static final Color GRIS_FONDO = new Color(249, 250, 251);
    private static final Color GRIS_TEXTO = new Color(107, 114, 128);

    private static final Font F_EMPRESA = new Font(Font.HELVETICA, 12, Font.BOLD, Color.BLACK);
    private static final Font F_TITULO = new Font(Font.HELVETICA, 13, Font.BOLD, Color.WHITE);
    private static final Font F_SUBTITULO = new Font(Font.HELVETICA, 8, Font.NORMAL, Color.WHITE);
    private static final Font F_SECCION = new Font(Font.HELVETICA, 8, Font.BOLD, Color.WHITE);
    private static final Font F_LABEL = new Font(Font.HELVETICA, 6.5f, Font.NORMAL, GRIS_TEXTO);
    private static final Font F_VALOR = new Font(Font.HELVETICA, 8.5f, Font.BOLD, Color.BLACK);
    private static final Font F_TEXTO = new Font(Font.HELVETICA, 8.5f, Font.NORMAL, Color.BLACK);
    private static final Font F_TEXTO_GRIS = new Font(Font.HELVETICA, 7.5f, Font.NORMAL, GRIS_TEXTO);
    private static final Font F_TOTAL = new Font(Font.HELVETICA, 8.5f, Font.BOLD, Color.BLACK);
    private static final Font F_NETO = new Font(Font.HELVETICA, 13, Font.BOLD, AZUL);
    private static final Font F_COPIA = new Font(Font.HELVETICA, 7, Font.BOLD, AZUL);

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final BoletaPagoService boletaPagoService;
    private final AuditoriaPlanillaService auditoriaPlanillaService;
    private final PeriodoPlanillaRepository periodoPlanillaRepository;
    private final TrabajadorRepository trabajadorRepository;

    public BoletaPagoPdfService(
            BoletaPagoService boletaPagoService,
            AuditoriaPlanillaService auditoriaPlanillaService,
            PeriodoPlanillaRepository periodoPlanillaRepository,
            TrabajadorRepository trabajadorRepository
    ) {
        this.boletaPagoService = boletaPagoService;
        this.auditoriaPlanillaService = auditoriaPlanillaService;
        this.periodoPlanillaRepository = periodoPlanillaRepository;
        this.trabajadorRepository = trabajadorRepository;
    }

    public byte[] generarPdfBoleta(Long periodoPlanillaId, Long trabajadorId) {
        return generarPdfBoleta(periodoPlanillaId, trabajadorId, FORMATO_DIGITAL);
    }

    public byte[] generarPdfBoleta(Long periodoPlanillaId, Long trabajadorId, String formato) {
        String formatoFinal = formato == null ? FORMATO_DIGITAL : formato.toUpperCase(Locale.ROOT);

        if (!FORMATO_DIGITAL.equals(formatoFinal) && !FORMATO_DUPLICADO.equals(formatoFinal)) {
            throw new BusinessException("El formato de la boleta debe ser DIGITAL o DUPLICADO");
        }

        // Valida acceso a la empresa y arma los montos.
        BoletaPagoTrabajadorDTO boleta = boletaPagoService.generarBoletaTrabajador(
                periodoPlanillaId,
                trabajadorId
        );

        PeriodoPlanilla periodo = periodoPlanillaRepository.findById(periodoPlanillaId)
                .orElseThrow(() -> new ResourceNotFoundException("Periodo de planilla no encontrado"));

        Trabajador trabajador = trabajadorRepository.findById(trabajadorId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado"));

        Image logo = cargarLogo(periodo.getEmpresa());

        byte[] pdf;

        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            Document document = new Document(PageSize.A4, 32, 32, 30, 30);
            PdfWriter.getInstance(document, outputStream);
            document.open();

            if (FORMATO_DUPLICADO.equals(formatoFinal)) {
                agregarBoleta(document, boleta, logo, "ORIGINAL: TRABAJADOR", true);
                document.newPage();
                agregarBoleta(document, boleta, logo, "COPIA: EMPLEADOR", true);
            } else {
                agregarBoleta(document, boleta, logo, null, false);
            }

            document.close();
            pdf = outputStream.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Error al generar PDF de boleta de pago", e);
        }

        auditoriaPlanillaService.registrar(
                periodo.getEmpresa(),
                periodo,
                trabajador,
                null,
                "DESCARGAR_BOLETA_PDF",
                "Se descargó la boleta PDF (" + formatoFinal + ") del trabajador "
                        + trabajador.getNombres() + " " + trabajador.getApellidos()
                        + " del periodo " + periodo.getNombre()
        );

        return pdf;
    }

    // ---------------------------------------------------------------------
    // Una boleta completa
    // ---------------------------------------------------------------------

    private void agregarBoleta(
            Document document,
            BoletaPagoTrabajadorDTO b,
            Image logo,
            String etiquetaCopia,
            boolean firmaManuscrita
    ) throws Exception {
        document.add(encabezado(b, logo, etiquetaCopia));
        document.add(espacio(8));
        document.add(datosTrabajador(b));
        document.add(espacio(8));
        document.add(conceptos(b));
        document.add(espacio(8));
        document.add(neto(b));
        document.add(espacio(28));
        document.add(firmas(b, firmaManuscrita));
        document.add(espacio(10));
        document.add(pie(b, firmaManuscrita));
    }

    private PdfPTable encabezado(BoletaPagoTrabajadorDTO b, Image logo, String etiquetaCopia) throws Exception {
        PdfPTable tabla = new PdfPTable(logo != null ? 3 : 2);
        tabla.setWidthPercentage(100);
        tabla.setWidths(logo != null ? new float[]{12, 53, 35} : new float[]{65, 35});

        if (logo != null) {
            PdfPCell celdaLogo = new PdfPCell(logo, true);
            celdaLogo.setBorder(Rectangle.NO_BORDER);
            celdaLogo.setFixedHeight(52);
            celdaLogo.setPaddingRight(8);
            celdaLogo.setVerticalAlignment(Element.ALIGN_MIDDLE);
            tabla.addCell(celdaLogo);
        }

        Paragraph empresa = new Paragraph();
        empresa.setLeading(12);
        empresa.add(new Chunk(texto(b.getEmpresaRazonSocial()) + "\n", F_EMPRESA));
        empresa.add(new Chunk("RUC " + texto(b.getEmpresaRuc()) + "\n", F_TEXTO));
        if (b.getEmpresaDireccion() != null) {
            empresa.add(new Chunk(b.getEmpresaDireccion() + "\n", F_TEXTO_GRIS));
        }
        empresa.add(new Chunk("Régimen laboral: " + nombreRegimen(b.getEmpresaRegimenLaboral()), F_TEXTO_GRIS));

        PdfPCell celdaEmpresa = new PdfPCell(empresa);
        celdaEmpresa.setBorder(Rectangle.NO_BORDER);
        celdaEmpresa.setVerticalAlignment(Element.ALIGN_MIDDLE);
        tabla.addCell(celdaEmpresa);

        Paragraph titulo = new Paragraph();
        titulo.setLeading(13);
        titulo.setAlignment(Element.ALIGN_CENTER);
        boolean liquidacion = esLiquidacion(b);
        String nombreDocumento = liquidacion ? "LIQUIDACIÓN" : "CTS".equals(b.getPeriodoTipo()) ? "LIQUIDACIÓN CTS" : "BOLETA DE PAGO";
        titulo.add(new Chunk(nombreDocumento + "\n", F_TITULO));
        titulo.add(new Chunk((liquidacion ? "Beneficios sociales por cese" : texto(b.getPeriodoNombre())) + "\n", F_SUBTITULO));
        titulo.add(new Chunk("Del " + fecha(b.getPeriodoFechaInicio()) + " al " + fecha(b.getPeriodoFechaFin()), F_SUBTITULO));

        PdfPCell celdaTitulo = new PdfPCell(titulo);
        celdaTitulo.setBackgroundColor(AZUL);
        celdaTitulo.setBorder(Rectangle.NO_BORDER);
        celdaTitulo.setHorizontalAlignment(Element.ALIGN_CENTER);
        celdaTitulo.setVerticalAlignment(Element.ALIGN_MIDDLE);
        celdaTitulo.setPadding(8);
        tabla.addCell(celdaTitulo);

        if (etiquetaCopia != null) {
            PdfPCell copia = new PdfPCell(new Phrase(etiquetaCopia, F_COPIA));
            copia.setColspan(logo != null ? 3 : 2);
            copia.setBorder(Rectangle.NO_BORDER);
            copia.setHorizontalAlignment(Element.ALIGN_RIGHT);
            copia.setPaddingTop(4);
            tabla.addCell(copia);
        }

        return tabla;
    }

    private PdfPTable datosTrabajador(BoletaPagoTrabajadorDTO b) throws Exception {
        PdfPTable tabla = new PdfPTable(4);
        tabla.setWidthPercentage(100);
        tabla.setWidths(new float[]{34, 22, 22, 22});

        PdfPCell titulo = seccion("DATOS DEL TRABAJADOR");
        titulo.setColspan(4);
        tabla.addCell(titulo);

        String nombre = texto(b.getTrabajadorApellidos()) + ", " + texto(b.getTrabajadorNombres());
        String documento = texto(b.getTrabajadorTipoDocumento()) + " " + texto(b.getTrabajadorDocumento());

        tabla.addCell(dato("Apellidos y nombres", nombre));
        tabla.addCell(dato("Documento", documento));
        tabla.addCell(dato("Fecha de ingreso", fecha(b.getTrabajadorFechaIngreso())));
        tabla.addCell(dato("Sueldo básico", "S/ " + monto(b.getSueldoBase())));

        tabla.addCell(dato("Cargo", texto(b.getCargo())));
        tabla.addCell(dato("Área", texto(b.getArea())));
        tabla.addCell(dato("Sistema de pensión", sistemaPension(b)));
        tabla.addCell(dato("CUSPP", "AFP".equals(b.getSistemaPension()) ? texto(b.getCuspp()) : "-"));

        tabla.addCell(dato("Tipo de planilla", nombreTipo(b.getPeriodoTipo())));
        if (esLiquidacion(b)) {
            tabla.addCell(dato("Fecha de cese", fecha(b.getTrabajadorFechaCese())));
            tabla.addCell(dato("Motivo de cese", nombreMotivo(b.getMotivoCese())));
        } else {
            tabla.addCell(dato("Días laborados", b.getDiasLaborados() != null ? String.valueOf(b.getDiasLaborados()) : "-"));
            tabla.addCell(dato("Horas extra", horas(b.getHorasExtra())));
        }
        tabla.addCell(dato("Fecha de emisión", fecha(b.getFechaEmision())));

        return tabla;
    }

    /** Ingresos | Descuentos | Aportes del empleador, lado a lado. */
    private PdfPTable conceptos(BoletaPagoTrabajadorDTO b) throws Exception {
        PdfPTable tabla = new PdfPTable(3);
        tabla.setWidthPercentage(100);
        tabla.setWidths(new float[]{36, 36, 28});

        // Misma cantidad de filas en las tres columnas para que los totales queden alineados.
        int filas = Math.max(5, Math.max(filasDe(b.getIngresos()),
                Math.max(filasDe(b.getDescuentos()), filasDe(b.getAportesEmpleador()))));

        tabla.addCell(columnaConceptos("INGRESOS", b.getIngresos(), "Total ingresos", b.getTotalIngresos(), filas));
        tabla.addCell(columnaConceptos("DESCUENTOS", b.getDescuentos(), "Total descuentos", b.getTotalDescuentos(), filas));
        tabla.addCell(columnaConceptos("APORTES DEL EMPLEADOR", b.getAportesEmpleador(), "Total aportes",
                b.getTotalAportesEmpleador(), filas));

        return tabla;
    }

    private PdfPCell columnaConceptos(
            String titulo,
            List<BoletaPagoDetalleDTO> lineas,
            String etiquetaTotal,
            BigDecimal total,
            int filas
    ) throws Exception {
        PdfPTable interna = new PdfPTable(2);
        interna.setWidthPercentage(100);
        interna.setWidths(new float[]{68, 32});

        PdfPCell cabecera = seccion(titulo);
        cabecera.setColspan(2);
        interna.addCell(cabecera);

        int usadas = 0;

        if (lineas == null || lineas.isEmpty()) {
            interna.addCell(filaCompleta("Sin conceptos", F_TEXTO_GRIS));
            usadas++;
        } else {
            for (BoletaPagoDetalleDTO linea : lineas) {
                interna.addCell(celdaLinea(linea.getConceptoNombre(), Element.ALIGN_LEFT, F_TEXTO));
                interna.addCell(celdaLinea(monto(linea.getMonto()), Element.ALIGN_RIGHT, F_TEXTO));
                usadas++;

                for (String detalle : detalleConcepto(linea)) {
                    interna.addCell(filaCompleta("   " + detalle, F_TEXTO_GRIS));
                    usadas++;
                }
            }
        }

        for (; usadas < filas; usadas++) {
            interna.addCell(filaCompleta(" ", F_TEXTO));
        }

        PdfPCell etiqueta = celdaLinea(etiquetaTotal, Element.ALIGN_LEFT, F_TOTAL);
        PdfPCell valor = celdaLinea(monto(total), Element.ALIGN_RIGHT, F_TOTAL);
        for (PdfPCell c : new PdfPCell[]{etiqueta, valor}) {
            c.setBackgroundColor(GRIS_FONDO);
            c.setBorder(Rectangle.TOP);
            c.setBorderColor(GRIS_BORDE);
        }
        interna.addCell(etiqueta);
        interna.addCell(valor);

        PdfPCell contenedor = new PdfPCell(interna);
        contenedor.setBorderColor(GRIS_BORDE);
        contenedor.setPadding(0);
        return contenedor;
    }

    private PdfPTable neto(BoletaPagoTrabajadorDTO b) throws Exception {
        PdfPTable tabla = new PdfPTable(2);
        tabla.setWidthPercentage(100);
        tabla.setWidths(new float[]{70, 30});

        Paragraph letras = new Paragraph();
        letras.add(new Chunk("SON: ", F_TEXTO_GRIS));
        letras.add(new Chunk(MontoEnLetras.convertir(b.getNetoPagar()), F_TEXTO));

        PdfPCell izquierda = new PdfPCell(letras);
        izquierda.setBackgroundColor(AZUL_CLARO);
        izquierda.setBorderColor(AZUL);
        izquierda.setBorderWidthRight(0);
        izquierda.setPadding(10);
        izquierda.setVerticalAlignment(Element.ALIGN_MIDDLE);
        tabla.addCell(izquierda);

        Paragraph netoTexto = new Paragraph();
        netoTexto.setAlignment(Element.ALIGN_RIGHT);
        String etiquetaNeto = "CTS".equals(b.getPeriodoTipo()) ? "MONTO A DEPOSITAR"
                : esLiquidacion(b) ? "TOTAL A PAGAR" : "NETO A PAGAR";
        netoTexto.add(new Chunk(etiquetaNeto + "\n", F_LABEL));
        netoTexto.add(new Chunk("S/ " + monto(b.getNetoPagar()), F_NETO));

        PdfPCell derecha = new PdfPCell(netoTexto);
        derecha.setBackgroundColor(AZUL_CLARO);
        derecha.setBorderColor(AZUL);
        derecha.setBorderWidthLeft(0);
        derecha.setPadding(10);
        derecha.setHorizontalAlignment(Element.ALIGN_RIGHT);
        tabla.addCell(derecha);

        return tabla;
    }

    private PdfPTable firmas(BoletaPagoTrabajadorDTO b, boolean firmaManuscrita) throws Exception {
        PdfPTable tabla = new PdfPTable(3);
        tabla.setWidthPercentage(90);
        tabla.setWidths(new float[]{45, 10, 45});

        String representante = b.getRepresentanteLegal() != null
                ? b.getRepresentanteLegal()
                + (b.getRepresentanteNumeroDocumento() != null
                ? "\n" + texto(b.getRepresentanteTipoDocumento()) + " " + b.getRepresentanteNumeroDocumento()
                : "")
                : "Representante legal";

        tabla.addCell(firma("EMPLEADOR", texto(b.getEmpresaRazonSocial()) + "\n" + representante));

        PdfPCell separador = new PdfPCell(new Phrase(" "));
        separador.setBorder(Rectangle.NO_BORDER);
        tabla.addCell(separador);

        String trabajador = texto(b.getTrabajadorNombres()) + " " + texto(b.getTrabajadorApellidos())
                + "\n" + texto(b.getTrabajadorTipoDocumento()) + " " + texto(b.getTrabajadorDocumento());

        tabla.addCell(firma(firmaManuscrita ? "RECIBÍ CONFORME: TRABAJADOR" : "TRABAJADOR", trabajador));

        return tabla;
    }

    private Paragraph pie(BoletaPagoTrabajadorDTO b, boolean firmaManuscrita) {
        String texto = firmaManuscrita
                ? "Documento impreso en duplicado: el original queda con el trabajador y la copia firmada con el empleador."
                : "Documento emitido por medios electrónicos. El empleador debe conservar la constancia de recepción del trabajador.";

        if (esLiquidacion(b)) {
            texto = "Los beneficios sociales deben pagarse dentro de las 48 horas siguientes al cese. " + texto;
        }

        Paragraph p = new Paragraph(texto + "  ·  Generado con PlanillaPro", F_TEXTO_GRIS);
        p.setAlignment(Element.ALIGN_CENTER);
        return p;
    }

    // ---------------------------------------------------------------------
    // Piezas
    // ---------------------------------------------------------------------

    private PdfPCell seccion(String titulo) {
        PdfPCell celda = new PdfPCell(new Phrase(titulo, F_SECCION));
        celda.setBackgroundColor(AZUL);
        celda.setBorder(Rectangle.NO_BORDER);
        celda.setPaddingTop(4);
        celda.setPaddingBottom(5);
        celda.setPaddingLeft(6);
        return celda;
    }

    private PdfPCell dato(String etiqueta, String valor) {
        Paragraph p = new Paragraph();
        p.add(new Chunk(etiqueta.toUpperCase(Locale.ROOT) + "\n", F_LABEL));
        p.add(new Chunk(valor, F_VALOR));

        PdfPCell celda = new PdfPCell(p);
        celda.setBorderColor(GRIS_BORDE);
        celda.setPaddingLeft(6);
        celda.setPaddingTop(3);
        celda.setPaddingBottom(5);
        return celda;
    }

    /**
     * Detalle bajo el concepto: horas extra ("2 h al 25% + 1 h al 35%")
     * y sueldo prorrateado ("15 de 30 días").
     */
    private List<String> detalleConcepto(BoletaPagoDetalleDTO linea) {
        String obs = linea.getObservacion();
        if (obs == null) {
            return List.of();
        }
        boolean mostrar = ("HORAS_EXTRA".equals(linea.getConceptoCodigo()) && obs.contains(" h al "))
                || ("TRABAJO_DESCANSO".equals(linea.getConceptoCodigo()) && obs.contains(" h en día de descanso"))
                || ("SUELDO_BASICO".equals(linea.getConceptoCodigo()) && obs.endsWith(" días"))
                || (("CTS".equals(linea.getConceptoCodigo()) || "CTS_TRUNCA".equals(linea.getConceptoCodigo()))
                        && obs.startsWith("Sueldo "))
                || ("GRATIFICACION_TRUNCA".equals(linea.getConceptoCodigo()) && obs.contains(" del semestre"))
                || ("GRATIFICACION".equals(linea.getConceptoCodigo()) && obs.contains("incluye prom. "))
                || ("VACACIONES_TRUNCAS".equals(linea.getConceptoCodigo()) && obs.startsWith("Récord "))
                || ("VACACIONES_NO_GOZADAS".equals(linea.getConceptoCodigo()) && obs.contains(" días · "))
                || ("REMUNERACION_VACACIONAL".equals(linea.getConceptoCodigo()) && obs.contains(" de vacaciones ("))
                || ("INDEMNIZACION_VACACIONAL".equals(linea.getConceptoCodigo()) && obs.contains(" ÷ 30 × "))
                || ("INDEMNIZACION_DESPIDO".equals(linea.getConceptoCodigo()) && obs.contains("\nrem. "));
        return mostrar ? List.of(obs.split("\n")) : List.of();
    }

    private int filasDe(List<BoletaPagoDetalleDTO> lineas) {
        if (lineas == null || lineas.isEmpty()) {
            return 1;
        }
        return lineas.size() + lineas.stream().mapToInt(l -> detalleConcepto(l).size()).sum();
    }

    private PdfPCell filaCompleta(String texto, Font font) {
        PdfPCell celda = celdaLinea(texto, Element.ALIGN_LEFT, font);
        celda.setColspan(2);
        return celda;
    }

    private PdfPCell celdaLinea(String texto, int alineacion, Font font) {
        PdfPCell celda = new PdfPCell(new Phrase(texto, font));
        celda.setBorder(Rectangle.NO_BORDER);
        celda.setHorizontalAlignment(alineacion);
        celda.setPaddingLeft(6);
        celda.setPaddingRight(6);
        celda.setPaddingTop(3);
        celda.setPaddingBottom(3);
        celda.setMinimumHeight(17);
        return celda;
    }

    private PdfPCell firma(String titulo, String detalle) {
        Paragraph p = new Paragraph();
        p.setLeading(11);
        p.setAlignment(Element.ALIGN_CENTER);
        p.add(new Chunk(titulo + "\n", F_TOTAL));
        p.add(new Chunk(detalle, F_TEXTO_GRIS));

        PdfPCell celda = new PdfPCell(p);
        celda.setBorder(Rectangle.TOP);
        celda.setBorderColor(Color.BLACK);
        celda.setHorizontalAlignment(Element.ALIGN_CENTER);
        celda.setPaddingTop(5);
        return celda;
    }

    private Paragraph espacio(float alto) {
        Paragraph p = new Paragraph(" ");
        p.setLeading(alto);
        return p;
    }

    /** El logo se guarda como data URL. Si no se puede leer, la boleta sale sin logo. */
    private Image cargarLogo(Empresa empresa) {
        String logo = empresa.getLogo();

        if (logo == null || !logo.startsWith("data:image/") || !logo.contains(",")) {
            return null;
        }

        try {
            byte[] bytes = Base64.getDecoder().decode(logo.substring(logo.indexOf(',') + 1));
            return Image.getInstance(bytes);
        } catch (Exception e) {
            log.warn("No se pudo leer el logo de la empresa {}: {}", empresa.getId(), e.getMessage());
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // Formatos de texto
    // ---------------------------------------------------------------------

    private String sistemaPension(BoletaPagoTrabajadorDTO b) {
        if (!"AFP".equals(b.getSistemaPension())) {
            return "ONP";
        }
        String afp = b.getAfp() != null ? capitalizar(b.getAfp()) : "";
        String comision = "MIXTA".equals(b.getTipoComisionAfp()) ? "Mixta" : "Flujo";
        return ("AFP " + afp + " · " + comision).trim();
    }

    private String nombreRegimen(String regimen) {
        if ("PEQUENA_EMPRESA".equals(regimen)) {
            return "Pequeña empresa (REMYPE)";
        }
        if ("MICRO_EMPRESA".equals(regimen)) {
            return "Microempresa (REMYPE)";
        }
        return "General";
    }

    private String nombreTipo(String tipo) {
        if ("GRATIFICACION".equals(tipo)) {
            return "Gratificación";
        }
        if ("CTS".equals(tipo)) {
            return "CTS";
        }
        if ("LIQUIDACION".equals(tipo)) {
            return "Liquidación por cese";
        }
        if ("MENSUAL".equals(tipo)) {
            return "Mensual";
        }
        return texto(tipo);
    }

    private static boolean esLiquidacion(BoletaPagoTrabajadorDTO b) {
        return "LIQUIDACION".equals(b.getPeriodoTipo());
    }

    private String nombreMotivo(String motivo) {
        if (motivo == null) {
            return "-";
        }
        return switch (motivo) {
            case "RENUNCIA" -> "Renuncia";
            case "TERMINO_CONTRATO" -> "Término de contrato";
            case "MUTUO_DISENSO" -> "Mutuo disenso";
            case "DESPIDO" -> "Despido";
            case "JUBILACION" -> "Jubilación";
            case "FALLECIMIENTO" -> "Fallecimiento";
            default -> "Otro";
        };
    }

    private String capitalizar(String texto) {
        String t = texto.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private String texto(String valor) {
        return valor == null || valor.isBlank() ? "-" : valor;
    }

    private String fecha(LocalDate fecha) {
        return fecha == null ? "-" : fecha.format(FECHA);
    }

    private String monto(BigDecimal valor) {
        DecimalFormat formato = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return formato.format(valor == null ? BigDecimal.ZERO : valor);
    }

    private String horas(BigDecimal valor) {
        if (valor == null) {
            return "-";
        }
        if (valor.signum() == 0) {
            return "0";
        }
        return valor.stripTrailingZeros().toPlainString();
    }
}
