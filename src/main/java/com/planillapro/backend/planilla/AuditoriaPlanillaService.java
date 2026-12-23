package com.planillapro.backend.planilla;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.planilla.dto.AuditoriaPlanillaResponseDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.usuario.Usuario;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.planilla.dto.FiltroAuditoria;
import com.planillapro.backend.planilla.dto.OpcionesAuditoriaDTO;
import com.planillapro.backend.planilla.dto.PaginaAuditoriaDTO;
import com.planillapro.backend.shared.exception.BusinessException;

@Service
public class AuditoriaPlanillaService {

    private final AuditoriaPlanillaRepository auditoriaPlanillaRepository;
    private final AuthenticatedUserService authenticatedUserService;

    public AuditoriaPlanillaService(
            AuditoriaPlanillaRepository auditoriaPlanillaRepository,
            AuthenticatedUserService authenticatedUserService
    ) {
        this.auditoriaPlanillaRepository = auditoriaPlanillaRepository;
        this.authenticatedUserService = authenticatedUserService;
    }

    public void registrar(
            Empresa empresa,
            PeriodoPlanilla periodoPlanilla,
            Trabajador trabajador,
            DetallePlanilla detallePlanilla,
            String accion,
            String descripcion
    ) {
        Usuario usuarioActual = authenticatedUserService.obtenerUsuarioActual();

        AuditoriaPlanilla auditoria = new AuditoriaPlanilla();
        auditoria.setUsuario(usuarioActual);
        auditoria.setEmpresa(empresa);
        auditoria.setPeriodoPlanilla(periodoPlanilla);
        auditoria.setTrabajador(trabajador);
        auditoria.setDetallePlanilla(detallePlanilla);
        auditoria.setAccion(accion);
        auditoria.setDescripcion(descripcion);

        auditoriaPlanillaRepository.save(auditoria);
    }

    public List<AuditoriaPlanillaResponseDTO> listarPorPeriodo(Long periodoPlanillaId) {
        return auditoriaPlanillaRepository
                .findByPeriodoPlanillaIdOrderByFechaHoraDesc(periodoPlanillaId)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<AuditoriaPlanillaResponseDTO> listarPorEmpresaActual() {
        Long empresaIdActual = authenticatedUserService.obtenerEmpresaIdActual();

        return auditoriaPlanillaRepository
                .findTop200ByEmpresaIdOrderByFechaHoraDesc(empresaIdActual)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<AuditoriaPlanillaResponseDTO> listarPorAccion(String accion) {
        Long empresaIdActual = authenticatedUserService.obtenerEmpresaIdActual();

        return auditoriaPlanillaRepository
                .findByEmpresaIdAndAccionOrderByFechaHoraDesc(empresaIdActual, accion)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<AuditoriaPlanillaResponseDTO> listarPorPeriodoYAccion(
            Long periodoPlanillaId,
            String accion
    ) {
        return auditoriaPlanillaRepository
                .findByPeriodoPlanillaIdAndAccionOrderByFechaHoraDesc(periodoPlanillaId, accion)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<AuditoriaPlanillaResponseDTO> listarPorTrabajador(Long trabajadorId) {
        return auditoriaPlanillaRepository
                .findByTrabajadorIdOrderByFechaHoraDesc(trabajadorId)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public List<AuditoriaPlanillaResponseDTO> listarPorUsuario(Long usuarioId) {
        return auditoriaPlanillaRepository
                .findByUsuarioIdOrderByFechaHoraDesc(usuarioId)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    static final int TAMANO_MAXIMO = 100;
    static final int MAXIMO_CSV = 20_000;
    private static final Sort RECIENTES_PRIMERO = Sort.by(Sort.Order.desc("fechaHora"), Sort.Order.desc("id"));
    private static final DateTimeFormatter FECHA_CSV = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Una página de la auditoría de la empresa del usuario, filtrada en la base de datos. */
    @Transactional(readOnly = true)
    public PaginaAuditoriaDTO pagina(FiltroAuditoria filtro, int pagina, int tamano) {
        if (pagina < 0 || tamano < 1 || tamano > TAMANO_MAXIMO) {
            throw new BusinessException("La página debe ser 0 o más y el tamaño entre 1 y " + TAMANO_MAXIMO);
        }
        Page<AuditoriaPlanilla> resultado = auditoriaPlanillaRepository.findAll(
                AuditoriaEspecificaciones.de(authenticatedUserService.obtenerEmpresaIdActual(), filtro),
                PageRequest.of(pagina, tamano, RECIENTES_PRIMERO));
        return new PaginaAuditoriaDTO(
                resultado.getContent().stream().map(this::convertirAResponse).toList(),
                pagina, tamano, resultado.getTotalElements(), resultado.hasNext());
    }

    /** Totales por categoría y los usuarios y periodos que tienen registros (para los filtros). */
    @Transactional(readOnly = true)
    public OpcionesAuditoriaDTO opciones() {
        Long empresaId = authenticatedUserService.obtenerEmpresaIdActual();

        Map<String, Long> porCategoria = new LinkedHashMap<>();
        for (String c : List.of(CategoriaAuditoria.CALCULO, CategoriaAuditoria.MANUAL,
                CategoriaAuditoria.DESCARGA, CategoriaAuditoria.TRABAJADORES, CategoriaAuditoria.ACCESOS)) {
            porCategoria.put(c, 0L);
        }
        long total = 0;
        for (Object[] fila : auditoriaPlanillaRepository.contarPorAccion(empresaId)) {
            long cantidad = (Long) fila[1];
            porCategoria.merge(CategoriaAuditoria.de((String) fila[0]), cantidad, Long::sum);
            total += cantidad;
        }

        List<OpcionesAuditoriaDTO.Opcion> usuarios = auditoriaPlanillaRepository.usuariosConRegistros(empresaId)
                .stream()
                .map(u -> new OpcionesAuditoriaDTO.Opcion(u.getId(), u.getNombres() + " " + u.getApellidos()))
                .sorted(Comparator.comparing(OpcionesAuditoriaDTO.Opcion::nombre))
                .toList();
        List<OpcionesAuditoriaDTO.Opcion> periodos = auditoriaPlanillaRepository.periodosConRegistros(empresaId)
                .stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(PeriodoPlanilla::getFechaInicio).reversed())
                .map(p -> new OpcionesAuditoriaDTO.Opcion(p.getId(), p.getNombre()))
                .toList();

        return new OpcionesAuditoriaDTO(total, porCategoria, usuarios, periodos);
    }

    /** Lo filtrado en CSV (separado por ;, con BOM para que Excel lea bien las tildes). */
    @Transactional(readOnly = true)
    public byte[] csv(FiltroAuditoria filtro) {
        Page<AuditoriaPlanilla> registros = auditoriaPlanillaRepository.findAll(
                AuditoriaEspecificaciones.de(authenticatedUserService.obtenerEmpresaIdActual(), filtro),
                PageRequest.of(0, MAXIMO_CSV, RECIENTES_PRIMERO));

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("Fecha y hora;Usuario;Email;Acción;Periodo;Trabajador;Documento;Descripción\r\n");
        for (AuditoriaPlanilla a : registros.getContent()) {
            AuditoriaPlanillaResponseDTO r = convertirAResponse(a);
            csv.append(String.join(";",
                    celda(r.getFechaHora().format(FECHA_CSV)), celda(r.getUsuarioNombreCompleto()),
                    celda(r.getUsuarioEmail()), celda(CategoriaAuditoria.texto(r.getAccion())),
                    celda(r.getPeriodoNombre()), celda(r.getTrabajadorNombreCompleto()),
                    celda(r.getTrabajadorDocumento()), celda(r.getDescripcion())))
                    .append("\r\n");
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Entre comillas; si empieza con =, +, - o @ se antepone ' para que Excel no lo ejecute como fórmula. */
    static String celda(String valor) {
        if (valor == null) {
            return "\"\"";
        }
        String seguro = !valor.isEmpty() && "=+-@".indexOf(valor.charAt(0)) >= 0 ? "'" + valor : valor;
        return "\"" + seguro.replace("\"", "\"\"") + "\"";
    }

    private AuditoriaPlanillaResponseDTO convertirAResponse(AuditoriaPlanilla auditoria) {
        AuditoriaPlanillaResponseDTO response = new AuditoriaPlanillaResponseDTO();

        response.setId(auditoria.getId());

        response.setUsuarioId(auditoria.getUsuario().getId());
        response.setUsuarioNombreCompleto(
                auditoria.getUsuario().getNombres() + " " + auditoria.getUsuario().getApellidos()
        );
        response.setUsuarioEmail(auditoria.getUsuario().getEmail());

        response.setEmpresaId(auditoria.getEmpresa().getId());
        response.setEmpresaRazonSocial(auditoria.getEmpresa().getRazonSocial());

        if (auditoria.getPeriodoPlanilla() != null) {
            response.setPeriodoPlanillaId(auditoria.getPeriodoPlanilla().getId());
            response.setPeriodoNombre(auditoria.getPeriodoPlanilla().getNombre());
        }

        if (auditoria.getTrabajador() != null) {
            response.setTrabajadorId(auditoria.getTrabajador().getId());
            response.setTrabajadorNombreCompleto(
                    auditoria.getTrabajador().getNombres() + " " + auditoria.getTrabajador().getApellidos()
            );
            response.setTrabajadorDocumento(auditoria.getTrabajador().getNumeroDocumento());
        }

        if (auditoria.getDetallePlanilla() != null) {
            response.setDetallePlanillaId(auditoria.getDetallePlanilla().getId());
        }

        response.setAccion(auditoria.getAccion());
        response.setDescripcion(auditoria.getDescripcion());
        response.setFechaHora(auditoria.getFechaHora());

        return response;
    }
}