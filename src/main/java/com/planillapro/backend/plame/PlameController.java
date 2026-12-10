package com.planillapro.backend.plame;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/plame")
public class PlameController {

    private final PlameService plameService;

    public PlameController(PlameService plameService) {
        this.plameService = plameService;
    }

    @GetMapping("/periodo/{periodoId}/resumen")
    public PlameResumenDTO resumen(@PathVariable Long periodoId) {
        return plameService.resumen(periodoId);
    }

    @GetMapping("/periodo/{periodoId}/archivo")
    public ResponseEntity<byte[]> archivo(@PathVariable Long periodoId) {
        byte[] zip = plameService.zip(periodoId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + plameService.nombreZip(periodoId))
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(zip);
    }
}
