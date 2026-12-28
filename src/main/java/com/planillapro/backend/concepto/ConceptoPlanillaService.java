package com.planillapro.backend.concepto;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.concepto.dto.ConceptoPlanillaRequestDTO;
import com.planillapro.backend.concepto.dto.ConceptoPlanillaResponseDTO;
import com.planillapro.backend.periodo.PlanillasDesactualizadas;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;

/**
 * Conceptos de planilla.
 *
 * - Los del sistema (empresa_id null) son comunes a todas las empresas y no se editan:
 *   el cálculo de la planilla depende de ellos.
 * - Cada empresa puede crear sus propios ingresos y descuentos (bonos, adelantos, etc.).
 *   Solo los ve esa empresa.
 */
@Service
public class ConceptoPlanillaService {

    private static final int MAX_CODIGO = 50;


    private final ConceptoPlanillaRepository conceptoPlanillaRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final PlanillasDesactualizadas planillasDesactualizadas;

    public ConceptoPlanillaService(
            ConceptoPlanillaRepository conceptoPlanillaRepository,
            AuthenticatedUserService authenticatedUserService,
            PlanillasDesactualizadas planillasDesactualizadas
    ) {
        this.conceptoPlanillaRepository = conceptoPlanillaRepository;
        this.authenticatedUserService = authenticatedUserService;
        this.planillasDesactualizadas = planillasDesactualizadas;
    }

    /** Conceptos del sistema. */
    public List<ConceptoPlanillaResponseDTO> listar() {
        return conceptoPlanillaRepository.findByEmpresaIdIsNull().stream().map(this::convertirAResponse).toList();
    }

    /** Conceptos del sistema activos. */
    public List<ConceptoPlanillaResponseDTO> listarActivos() {
        return conceptoPlanillaRepository.findByEmpresaIdIsNullAndEstado("ACTIVO").stream()
                .map(this::convertirAResponse).toList();
    }

    /** Conceptos del sistema de un tipo. */
    public List<ConceptoPlanillaResponseDTO> listarPorTipo(String tipo) {
        return conceptoPlanillaRepository.findByEmpresaIdIsNullAndTipo(tipo).stream()
                .map(this::convertirAResponse).toList();
    }

    /** Conceptos del sistema (activos) + los propios de la empresa (también inactivos, para reactivarlos). */
    public List<ConceptoPlanillaResponseDTO> listarPorEmpresa(Long empresaId) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);
        return conceptoPlanillaRepository.findByEmpresaIdIsNullOrEmpresaIdOrderByIdAsc(empresaId).stream()
                .filter(c -> c.getEmpresaId() != null || "ACTIVO".equals(c.getEstado()))
                .map(this::convertirAResponse).toList();
    }

    public ConceptoPlanillaResponseDTO buscarPorId(Long id) {
        return convertirAResponse(obtener(id));
    }

    public ConceptoPlanillaResponseDTO buscarPorCodigo(String codigo) {
        ConceptoPlanilla concepto = conceptoPlanillaRepository.findByCodigo(codigo)
                .orElseThrow(() -> new ResourceNotFoundException("Concepto de planilla no encontrado"));
        validarVisible(concepto);
        return convertirAResponse(concepto);
    }

    @Transactional
    public ConceptoPlanillaResponseDTO crear(Long empresaId, ConceptoPlanillaRequestDTO request) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);
        String nombre = request.getNombre().trim();
        validarNombreLibre(empresaId, nombre, null);

        ConceptoPlanilla concepto = new ConceptoPlanilla();
        concepto.setEmpresaId(empresaId);
        concepto.setCodigo(generarCodigo(empresaId, nombre));
        concepto.setTipo(request.getTipo());
        aplicar(concepto, request, nombre);
        return convertirAResponse(conceptoPlanillaRepository.save(concepto));
    }

    @Transactional
    public ConceptoPlanillaResponseDTO actualizar(Long id, ConceptoPlanillaRequestDTO request) {
        ConceptoPlanilla concepto = obtenerEditable(id);
        if (!concepto.getTipo().equals(request.getTipo())) {
            throw new BusinessException("No se puede cambiar el tipo de un concepto. Crea uno nuevo.");
        }
        String nombre = request.getNombre().trim();
        validarNombreLibre(concepto.getEmpresaId(), nombre, concepto.getId());
        String antes = comoSeCalcula(concepto);
        // Primero sobre una copia: si el cambio se rechaza, el concepto no queda modificado.
        ConceptoPlanilla propuesto = new ConceptoPlanilla();
        aplicar(propuesto, request, nombre);
        if (!antes.equals(comoSeCalcula(propuesto))
                || !java.util.Objects.equals(concepto.getCodigoPlame(), propuesto.getCodigoPlame())) {
            conceptoPlanillaRepository.planillaCerradaQueLoUsa(concepto.getId()).ifPresent(cerrada -> {
                throw new BusinessException("Este concepto ya se usó en una planilla cerrada (" + cerrada + "). Cambiar si es"
                        + " remunerativo, variable, afecto a quinta o su código PLAME alteraría lo que esa planilla"
                        + " declara a AFPnet y PLAME. Crea un concepto nuevo y desactiva este.");
            });
        }
        aplicar(concepto, request, nombre);
        ConceptoPlanilla guardado = conceptoPlanillaRepository.save(concepto);
        String despues = comoSeCalcula(guardado);
        if (!antes.equals(despues)) {
            planillasDesactualizadas.conceptoCambiado(guardado.getEmpresaId(), guardado.getId(),
                    "cambió el concepto " + guardado.getNombre() + " (" + despues + ")");
        }
        return convertirAResponse(guardado);
    }

    /**
     * Lo que el cálculo lee del concepto; el nombre, la descripción y el código PLAME no cambian montos.
     * El código PLAME sí cambia lo que se declara, por eso se bloquea junto con esto si hay planillas cerradas.
     */
    private static String comoSeCalcula(ConceptoPlanilla c) {
        return (Boolean.TRUE.equals(c.getEsRemunerativo()) ? "remunerativo" : "no remunerativo")
                + (Boolean.TRUE.equals(c.getEsVariable()) ? ", variable" : "")
                + (Boolean.TRUE.equals(c.getAfectaQuinta()) ? ", afecto a quinta" : ", no afecto a quinta");
    }

    /** Un concepto inactivo no se puede agregar a nuevas planillas; lo ya registrado se mantiene. */
    @Transactional
    public ConceptoPlanillaResponseDTO cambiarEstado(Long id, boolean activo) {
        ConceptoPlanilla concepto = obtenerEditable(id);
        concepto.setEstado(activo ? "ACTIVO" : "INACTIVO");
        return convertirAResponse(conceptoPlanillaRepository.save(concepto));
    }

    /** Solo ingresos remunerativos pagan aportes y pueden ser variables; los descuentos nunca. */
    private static void aplicar(ConceptoPlanilla concepto, ConceptoPlanillaRequestDTO request, String nombre) {
        boolean ingreso = "INGRESO".equals(request.getTipo());
        boolean remunerativo = ingreso && Boolean.TRUE.equals(request.getEsRemunerativo());
        boolean variable = remunerativo && Boolean.TRUE.equals(request.getEsVariable());

        if (ingreso && !remunerativo && Boolean.TRUE.equals(request.getEsVariable())) {
            throw new BusinessException("Solo un ingreso remunerativo puede ser variable");
        }

        concepto.setNombre(nombre);
        concepto.setDescripcion(request.getDescripcion() == null || request.getDescripcion().isBlank()
                ? null : request.getDescripcion().trim());
        concepto.setEsRemunerativo(remunerativo);
        concepto.setAfectaAfpOnp(remunerativo);
        concepto.setAfectaEssalud(remunerativo);
        concepto.setEsVariable(variable);
        // Toda remuneración paga quinta; un ingreso no remunerativo puede no pagarla (p. ej. movilidad).
        concepto.setAfectaQuinta(ingreso && (remunerativo || !Boolean.FALSE.equals(request.getAfectaQuinta())));
        concepto.setCodigoPlame(codigoPlame(ingreso, request.getCodigoPlame()));
    }

    /** Ingresos de la Tabla 22 que puede usar una empresa, y los descuentos (serie 700). */
    public static final java.util.Set<String> PLAME_INGRESOS = java.util.Set.of(
            "0103", "0104", "0302", "0305", "0306", "0403", "0902", "0908", "0909", "0910", "0911", "0917");
    public static final java.util.Set<String> PLAME_DESCUENTOS = java.util.Set.of(
            "0701", "0702", "0703", "0704", "0705", "0706", "0707");

    private static String codigoPlame(boolean ingreso, String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return ingreso ? "0306" : "0706";
        }
        if (!(ingreso ? PLAME_INGRESOS : PLAME_DESCUENTOS).contains(codigo)) {
            throw new BusinessException("El código PLAME " + codigo + " no corresponde a un "
                    + (ingreso ? "ingreso" : "descuento") + " de la empresa");
        }
        return codigo;
    }

    private void validarNombreLibre(Long empresaId, String nombre, Long excluirId) {
        boolean repetido = conceptoPlanillaRepository.findByEmpresaIdIsNullOrEmpresaIdOrderByIdAsc(empresaId).stream()
                .anyMatch(c -> !c.getId().equals(excluirId) && c.getNombre().trim().equalsIgnoreCase(nombre));
        if (repetido) {
            throw new BusinessException("Ya existe un concepto llamado \"" + nombre + "\"");
        }
    }

    /** E{empresa}_{NOMBRE}: no choca con los códigos del sistema ni con los de otra empresa. */
    private String generarCodigo(Long empresaId, String nombre) {
        String slug = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        String base = "E" + empresaId + "_" + (slug.isEmpty() ? "CONCEPTO" : slug);
        base = base.length() > MAX_CODIGO - 3 ? base.substring(0, MAX_CODIGO - 3) : base;
        String codigo = base;
        for (int i = 2; conceptoPlanillaRepository.existsByCodigo(codigo); i++) {
            codigo = base + "_" + i;
        }
        return codigo;
    }

    private ConceptoPlanilla obtener(Long id) {
        ConceptoPlanilla concepto = conceptoPlanillaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Concepto de planilla no encontrado"));
        validarVisible(concepto);
        return concepto;
    }

    private ConceptoPlanilla obtenerEditable(Long id) {
        ConceptoPlanilla concepto = obtener(id);
        if (concepto.getEmpresaId() == null) {
            throw new BusinessException("Los conceptos del sistema no se pueden modificar");
        }
        return concepto;
    }

    /**
     * Un concepto de otra empresa se comporta como inexistente: 404, igual que un código que no existe.
     * Con 403 se podía probar códigos (BONO_GERENCIA, COMISION_VENTAS…) y saber cuáles usan otras empresas.
     */
    private void validarVisible(ConceptoPlanilla concepto) {
        if (concepto.getEmpresaId() == null) {
            return;
        }
        try {
            authenticatedUserService.validarAccesoEmpresa(concepto.getEmpresaId());
        } catch (AccessDeniedAppException e) {
            throw new ResourceNotFoundException("Concepto de planilla no encontrado");
        }
    }

    private ConceptoPlanillaResponseDTO convertirAResponse(ConceptoPlanilla concepto) {
        ConceptoPlanillaResponseDTO response = new ConceptoPlanillaResponseDTO();

        response.setId(concepto.getId());
        response.setCodigo(concepto.getCodigo());
        response.setNombre(concepto.getNombre());
        response.setDescripcion(concepto.getDescripcion());

        response.setTipo(concepto.getTipo());
        response.setFormula(concepto.getFormula());

        response.setEsRemunerativo(concepto.getEsRemunerativo());
        response.setAfectaAfpOnp(concepto.getAfectaAfpOnp());
        response.setAfectaEssalud(concepto.getAfectaEssalud());
        response.setEsVariable(concepto.getEsVariable());
        response.setAfectaQuinta(concepto.getAfectaQuinta());
        response.setCodigoPlame(concepto.getCodigoPlame());
        response.setEmpresaId(concepto.getEmpresaId());
        response.setEditable(concepto.getEmpresaId() != null);
        response.setManual(concepto.esManual());

        response.setEstado(concepto.getEstado());

        response.setCreatedAt(concepto.getCreatedAt());
        response.setUpdatedAt(concepto.getUpdatedAt());

        return response;
    }
}
