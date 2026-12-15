package com.planillapro.backend.trabajador;

import com.planillapro.backend.trabajador.dto.TrabajadorRequestDTO;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FechaNacimientoObligatoriaTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> erroresDeNacimiento(LocalDate fecha) {
        TrabajadorRequestDTO dto = new TrabajadorRequestDTO();
        dto.setFechaNacimiento(fecha);
        return validator.validateProperty(dto, "fechaNacimiento").stream()
                .map(ConstraintViolation::getMessage)
                .collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void sinFechaDeNacimientoNoSeAcepta() {
        assertThat(erroresDeNacimiento(null)).containsExactly("La fecha de nacimiento es obligatoria");
    }

    @Test
    void unaFechaFuturaOdeHoyNoSeAcepta() {
        assertThat(erroresDeNacimiento(LocalDate.now().plusDays(1)))
                .containsExactly("La fecha de nacimiento debe ser anterior a hoy");
        assertThat(erroresDeNacimiento(LocalDate.now()))
                .containsExactly("La fecha de nacimiento debe ser anterior a hoy");
    }

    @Test
    void unaFechaPasadaSeAcepta() {
        assertThat(erroresDeNacimiento(LocalDate.of(1995, 6, 15))).isEmpty();
    }
}
