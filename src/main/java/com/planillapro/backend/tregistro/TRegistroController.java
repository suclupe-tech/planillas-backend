package com.planillapro.backend.tregistro;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/t-registro")
public class TRegistroController {

    private final TRegistroService service;

    public TRegistroController(TRegistroService service) {
        this.service = service;
    }

    @GetMapping("/resumen")
    public TRegistroResumenDTO resumen(@RequestParam(defaultValue = TRegistroService.MOVIMIENTOS) String modo,
                                       @RequestParam(required = false) Integer anio,
                                       @RequestParam(required = false) Integer mes) {
        return service.resumen(modo, anio, mes);
    }

    @GetMapping("/archivo")
    public ResponseEntity<byte[]> archivo(@RequestParam(defaultValue = TRegistroService.MOVIMIENTOS) String modo,
                                          @RequestParam(required = false) Integer anio,
                                          @RequestParam(required = false) Integer mes) {
        byte[] zip = service.zip(modo, anio, mes);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + service.nombreZip(modo, anio, mes))
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(zip);
    }
}
