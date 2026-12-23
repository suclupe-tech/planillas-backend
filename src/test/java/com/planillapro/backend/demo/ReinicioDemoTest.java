package com.planillapro.backend.demo;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** La demo vacía la base al arrancar: nunca debe hacerlo si hay datos de una empresa real. */
@SpringBootTest
@Transactional
class ReinicioDemoTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EmpresaRepository empresas;

    @Test
    void unaEmpresaQueNoEsLaDemoImpideBorrarLaBase() {
        Empresa real = new Empresa();
        real.setRuc("20111222333");
        real.setRazonSocial("EMPRESA REAL S.A.C.");
        real.setRegimenLaboral("GENERAL");
        empresas.saveAndFlush(real);

        assertThat(ReinicioDemo.tieneEmpresasReales(dataSource)).isTrue();
    }

    @Test
    void lasEmpresasCreadasDespuesDeLaDemoNoImpidenElReinicio() {
        // La plataforma y las empresas que crean los visitantes tienen un id mayor que la demo.
        assertThat(ReinicioDemo.hayEmpresasReales(1L, 2L)).isFalse();
        assertThat(ReinicioDemo.hayEmpresasReales(1L, null)).isFalse();
        assertThat(ReinicioDemo.hayEmpresasReales(null, null)).isFalse();
    }

    @Test
    void unaEmpresaAnteriorALaDemoOSinDemoEsReal() {
        // Si alguien arrancó la demo sobre una base real, sus empresas son anteriores a la demo.
        assertThat(ReinicioDemo.hayEmpresasReales(10L, 3L)).isTrue();
        assertThat(ReinicioDemo.hayEmpresasReales(null, 3L)).isTrue();
    }
}
