package com.planillapro.backend.planilla;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planillapro.backend.planilla.dto.AuditoriaPlanillaResponseDTO;
import com.planillapro.backend.planilla.dto.FiltroAuditoria;
import com.planillapro.backend.planilla.dto.OpcionesAuditoriaDTO;
import com.planillapro.backend.planilla.dto.PaginaAuditoriaDTO;

@RestController
@RequestMapping("/api/auditoria-planilla")
public class AuditoriaPlanillaController {

    private final AuditoriaPlanillaService auditoriaPlanillaService;

    public AuditoriaPlanillaController(AuditoriaPlanillaService auditoriaPlanillaService) {
        this.auditoriaPlanillaService = auditoriaPlanillaService;
    }

    @GetMapping("/periodo/{periodoPlanillaId}")
    public List<AuditoriaPlanillaResponseDTO> listarPorPeriodo(
            @PathVariable Long periodoPlanillaId
    ) {
        return auditoriaPlanillaService.listarPorPeriodo(periodoPlanillaId);
    }

    /** Una página de la auditoría de la empresa, del más reciente al más antiguo, con filtros opcionales. */
    @GetMapping("/empresa-actual/pagina")
    public PaginaAuditoriaDTO pagina(
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "40") int tamano,
            @RequestParam(required = false) String categoria,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) Long periodoId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta
    ) {
        return auditoriaPlanillaService.pagina(
                new FiltroAuditoria(categoria, usuarioId, periodoId, q, desde, hasta), pagina, tamano);
    }

    /** Totales por categoría y opciones de los filtros (usuarios y periodos con registros). */
    @GetMapping("/empresa-actual/opciones")
    public OpcionesAuditoriaDTO opciones() {
        return auditoriaPlanillaService.opciones();
    }

    @GetMapping("/empresa-actual/csv")
    public ResponseEntity<byte[]> csv(
            @RequestParam(required = false) String categoria,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) Long periodoId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta
    ) {
        byte[] contenido = auditoriaPlanillaService.csv(
                new FiltroAuditoria(categoria, usuarioId, periodoId, q, desde, hasta));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"auditoria-" + LocalDate.now() + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(contenido);
    }

    /** Los 200 registros más recientes. Para recorrer todo el historial usar /empresa-actual/pagina. */
    @GetMapping("/empresa-actual")
    public List<AuditoriaPlanillaResponseDTO> listarPorEmpresaActual() {
        return auditoriaPlanillaService.listarPorEmpresaActual();
    }

    @GetMapping("/accion/{accion}")
    public List<AuditoriaPlanillaResponseDTO> listarPorAccion(
            @PathVariable String accion
    ) {
        return auditoriaPlanillaService.listarPorAccion(accion);
    }

    @GetMapping("/periodo/{periodoPlanillaId}/accion/{accion}")
    public List<AuditoriaPlanillaResponseDTO> listarPorPeriodoYAccion(
            @PathVariable Long periodoPlanillaId,
            @PathVariable String accion
    ) {
        return auditoriaPlanillaService.listarPorPeriodoYAccion(
                periodoPlanillaId,
                accion
        );
    }

    @GetMapping("/trabajador/{trabajadorId}")
    public List<AuditoriaPlanillaResponseDTO> listarPorTrabajador(
            @PathVariable Long trabajadorId
    ) {
        return auditoriaPlanillaService.listarPorTrabajador(trabajadorId);
    }

    @GetMapping("/usuario/{usuarioId}")
    public List<AuditoriaPlanillaResponseDTO> listarPorUsuario(
            @PathVariable Long usuarioId
    ) {
        return auditoriaPlanillaService.listarPorUsuario(usuarioId);
    }
}