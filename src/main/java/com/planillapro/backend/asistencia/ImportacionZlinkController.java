package com.planillapro.backend.asistencia;

import com.planillapro.backend.asistencia.dto.ImportacionZlinkDTO;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Importación del reporte "Primero y último" de ZKBio Zlink.
 * Primero vista previa (no guarda nada); luego importar con el mismo archivo.
 */
@RestController
@RequestMapping("/api/asistencias/importar-zlink")
public class ImportacionZlinkController {

    private final ImportacionZlinkService service;

    public ImportacionZlinkController(ImportacionZlinkService service) {
        this.service = service;
    }

    @PostMapping(value = "/vista-previa", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportacionZlinkDTO vistaPrevia(@RequestParam Long empresaId,
                                           @RequestParam("archivo") MultipartFile archivo) {
        return service.vistaPrevia(empresaId, archivo);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportacionZlinkDTO importar(@RequestParam Long empresaId,
                                        @RequestParam("archivo") MultipartFile archivo) {
        return service.importar(empresaId, archivo);
    }
}
