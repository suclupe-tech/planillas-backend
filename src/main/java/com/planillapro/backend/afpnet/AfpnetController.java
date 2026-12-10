package com.planillapro.backend.afpnet;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/afpnet")
public class AfpnetController {

    private final AfpnetService afpnetService;

    public AfpnetController(AfpnetService afpnetService) {
        this.afpnetService = afpnetService;
    }

    @GetMapping("/periodo/{periodoId}/resumen")
    public AfpnetResumenDTO resumen(@PathVariable Long periodoId) {
        return afpnetService.resumen(periodoId);
    }

    @GetMapping("/periodo/{periodoId}/archivo")
    public ResponseEntity<byte[]> archivo(@PathVariable Long periodoId) {
        AfpnetService.Exportacion e = afpnetService.archivo(periodoId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + e.resumen().archivo())
                .contentType(new MediaType("text", "plain", StandardCharsets.ISO_8859_1))
                .body(e.texto().getBytes(StandardCharsets.ISO_8859_1));
    }
}
