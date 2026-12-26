package com.planillapro.backend.vacacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.periodo.PeriodoPlanilla;
import com.planillapro.backend.periodo.PeriodoPlanillaRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.vacacion.dto.AcumulacionRequestDTO;
import com.planillapro.backend.vacacion.dto.AcumulacionResponseDTO;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AcumulacionVacacionesServiceTest {

    @Mock private VacacionRepository vacacionRepository;
    @Mock private AcumulacionVacacionesRepository acumulacionRepository;
    @Mock private TrabajadorRepository trabajadorRepository;
    @Mock private PeriodoPlanillaRepository periodoPlanillaRepository;
    @Mock private AuthenticatedUserService authenticatedUserService;

    @Mock
    private com.planillapro.backend.periodo.PlanillasDesactualizadas planillasDesactualizadas;

    @InjectMocks
    private VacacionService service;

    @BeforeEach
    void trabajador() {
        Empresa empresa = new Empresa();
        empresa.setId(1L);
        Trabajador t = new Trabajador();
        t.setId(9L);
        t.setEmpresa(empresa);
        t.setFechaIngreso(LocalDate.of(2024, 1, 1)); // plazo normal del año 1: 31/12/2025
        when(trabajadorRepository.findById(9L)).thenReturn(Optional.of(t));
        when(acumulacionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private static AcumulacionRequestDTO acuerdo(int anio, String fecha) {
        return new AcumulacionRequestDTO(anio, LocalDate.parse(fecha), null);
    }

    @Test
    void registraElAcuerdoYQuedaPendienteSinDescansoDeSieteDias() {
        AcumulacionResponseDTO r = service.registrarAcumulacion(9L, acuerdo(1, "2025-06-01"));

        assertThat(r.limiteNormal()).isEqualTo(LocalDate.of(2025, 12, 31));
        assertThat(r.limiteExtendido()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(r.estado()).isEqualTo("SIN_EFECTO"); // hoy ya pasó el 31/12/2025 sin los 7 días
    }

    @Test
    void elAcuerdoDebeSerAntesDelVencimiento() {
        assertThatThrownBy(() -> service.registrarAcumulacion(9L, acuerdo(1, "2026-01-05")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("antes de que venza el plazo del año 1 (31/12/2025)");
    }

    @Test
    void noSeAcumulanDosAniosSeguidos() {
        when(acumulacionRepository.aniosDe(9L)).thenReturn(List.of(1));

        assertThatThrownBy(() -> service.registrarAcumulacion(9L, acuerdo(2, "2026-06-01")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("hasta dos descansos seguidos");
        verify(acumulacionRepository, never()).save(any());
    }

    @Test
    void noSeCambiaSiLaPlanillaDelVencimientoEstaCerrada() {
        PeriodoPlanilla enero = new PeriodoPlanilla();
        enero.setTipo("MENSUAL");
        enero.setEstado("CERRADO");
        enero.setFechaInicio(LocalDate.of(2026, 1, 1));
        enero.setFechaFin(LocalDate.of(2026, 1, 31));
        when(periodoPlanillaRepository.findByEmpresaId(1L)).thenReturn(List.of(enero));

        assertThatThrownBy(() -> service.registrarAcumulacion(9L, acuerdo(1, "2025-06-01")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cerrada");
    }
}
