package com.planillapro.backend.concepto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.planillapro.backend.concepto.dto.ConceptoPlanillaRequestDTO;
import com.planillapro.backend.concepto.dto.ConceptoPlanillaResponseDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;

class ConceptoPlanillaServiceTest {

    private ConceptoPlanillaRepository repository;
    private ConceptoPlanillaService service;

    @BeforeEach
    void setUp() {
        repository = mock(ConceptoPlanillaRepository.class);
        service = new ConceptoPlanillaService(repository, mock(AuthenticatedUserService.class),
                mock(com.planillapro.backend.periodo.PlanillasDesactualizadas.class));
        when(repository.save(any())).thenAnswer(i -> {
            ConceptoPlanilla c = i.getArgument(0);
            if (c.getId() == null) {
                c.setId(99L);
            }
            return c;
        });
        when(repository.existsByCodigo(anyString())).thenReturn(false);
        when(repository.findByEmpresaIdIsNullOrEmpresaIdOrderByIdAsc(any())).thenReturn(List.of(sistema(3L, "Horas extra")));
    }

    private static ConceptoPlanilla sistema(Long id, String nombre) {
        ConceptoPlanilla c = new ConceptoPlanilla();
        c.setId(id);
        c.setNombre(nombre);
        c.setCodigo("HORAS_EXTRA");
        c.setTipo("INGRESO");
        return c;
    }

    private static ConceptoPlanillaRequestDTO request(String nombre, String tipo, boolean remunerativo, boolean variable) {
        ConceptoPlanillaRequestDTO r = new ConceptoPlanillaRequestDTO();
        r.setNombre(nombre);
        r.setTipo(tipo);
        r.setEsRemunerativo(remunerativo);
        r.setEsVariable(variable);
        return r;
    }

    @Test
    void ingresoRemunerativo_pagaAportes_yCodigoConPrefijoDeEmpresa() {
        ConceptoPlanillaResponseDTO c = service.crear(1L, request("Bono de producción", "INGRESO", true, true));

        assertThat(c.getCodigo()).isEqualTo("E1_BONO_DE_PRODUCCION");
        assertThat(c.getAfectaAfpOnp()).isTrue();
        assertThat(c.getAfectaEssalud()).isTrue();
        assertThat(c.getEsVariable()).isTrue();
        assertThat(c.getEditable()).isTrue();
    }

    @Test
    void descuento_nuncaRemunerativoNiVariable() {
        ConceptoPlanillaResponseDTO c = service.crear(1L, request("Préstamo", "DESCUENTO", true, true));

        assertThat(c.getEsRemunerativo()).isFalse();
        assertThat(c.getAfectaAfpOnp()).isFalse();
        assertThat(c.getEsVariable()).isFalse();
    }

    @Test
    void variableSinSerRemunerativo_error() {
        assertThatThrownBy(() -> service.crear(1L, request("Movilidad", "INGRESO", false, true)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("remunerativo");
    }

    @Test
    void nombreRepetidoConUnoDelSistema_error() {
        assertThatThrownBy(() -> service.crear(1L, request("horas EXTRA ", "INGRESO", true, false)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Ya existe");
    }

    @Test
    void conceptoDelSistema_noSeEdita() {
        when(repository.findById(3L)).thenReturn(Optional.of(sistema(3L, "Horas extra")));

        assertThatThrownBy(() -> service.actualizar(3L, request("Horas extra", "INGRESO", true, true)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("sistema");
        assertThatThrownBy(() -> service.cambiarEstado(3L, false))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void codigoRepetido_agregaSufijo() {
        when(repository.existsByCodigo("E1_BONO")).thenReturn(true);
        assertThat(service.crear(1L, request("Bono", "INGRESO", false, false)).getCodigo()).isEqualTo("E1_BONO_2");
    }
}
