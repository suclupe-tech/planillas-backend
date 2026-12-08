package com.planillapro.backend.parametro;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.planillapro.backend.parametro.dto.ParametroLegalRequestDTO;
import com.planillapro.backend.parametro.dto.ParametroLegalResponseDTO;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/parametros-legales")
public class ParametroLegalController {

    private final ParametroLegalService parametroLegalService;

    public ParametroLegalController(ParametroLegalService parametroLegalService) {
        this.parametroLegalService = parametroLegalService;
    }

    @GetMapping
    public List<ParametroLegalResponseDTO> listar() {
        return parametroLegalService.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ParametroLegalResponseDTO crear(@Valid @RequestBody ParametroLegalRequestDTO request) {
        return parametroLegalService.crear(request);
    }
}
