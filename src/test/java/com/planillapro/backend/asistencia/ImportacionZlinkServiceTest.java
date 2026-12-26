package com.planillapro.backend.asistencia;

import com.planillapro.backend.asistencia.dto.ImportacionZlinkDTO;
import com.planillapro.backend.horario.HorarioEmpresaService;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImportacionZlinkServiceTest {

    @Mock
    private AsistenciaRepository asistenciaRepository;

    @Mock
    private TrabajadorRepository trabajadorRepository;

    @Mock
    private HorarioEmpresaService horarioEmpresaService;

    @Mock
    private AuthenticatedUserService authenticatedUserService;

    @Mock
    private com.planillapro.backend.asistencia.AuditoriaAsistencia auditoriaAsistencia;

    @Mock
    private com.planillapro.backend.periodo.PlanillasDesactualizadas planillasDesactualizadas;

    @InjectMocks
    private ImportacionZlinkService service;

    private MockMultipartFile archivo() throws Exception {
        byte[] excel = new ZlinkPrueba()
                .marca("000101", "2026-12-07", "08:00", "18:00", 2)   // nueva, jornada 9 h -> 0 extra
                .marca("000101", "2026-12-08", "07:46", "19:16", 2)   // nueva, 1.5 h extra
                .marca("000102", "2026-12-07", "08:05", "08:05", 1)   // una sola marca
                .marca("000102", "2026-12-08", "08:00", "17:00", 2)   // ya registrada a mano
                .marca("999999", "2026-12-07", "08:00", "17:00", 2)   // código sin trabajador
                .marca("000101", "2026-12-07", "08:00", "18:00", 2)   // repetida en el archivo
                .bytes();
        return new MockMultipartFile("archivo", "zlink.xlsx", null, excel);
    }

    private void preparar() {
        when(trabajadorRepository.findByEmpresaId(1L)).thenReturn(List.of(
                trabajador(10L, "000101"), trabajador(11L, "000102"), trabajador(12L, null)));
        lenient().when(asistenciaRepository.existsByTrabajadorIdAndFecha(any(), any())).thenReturn(false);
        when(asistenciaRepository.existsByTrabajadorIdAndFecha(11L, LocalDate.of(2026, 12, 8))).thenReturn(true);
        lenient().when(horarioEmpresaService.diaDe(any(), any()))
                .thenReturn(new DiaHorarioDTO(1, new BigDecimal("9"), 60));
    }

    @Test
    void vistaPreviaClasificaCadaFilaSinGuardar() throws Exception {
        preparar();

        ImportacionZlinkDTO r = service.vistaPrevia(1L, archivo());

        assertThat(r.total()).isEqualTo(6);
        assertThat(r.nuevas()).isEqualTo(2);
        assertThat(r.unaMarca()).isEqualTo(1);
        assertThat(r.yaRegistradas()).isEqualTo(1);
        assertThat(r.sinTrabajador()).isEqualTo(1);
        assertThat(r.errores()).isEqualTo(1);
        assertThat(r.guardadas()).isZero();
        assertThat(r.horasExtra()).isEqualByComparingTo("1.50");
        assertThat(r.filas()).extracting(ImportacionZlinkDTO.Fila::estado).containsExactly(
                "NUEVA", "NUEVA", "UNA_MARCA", "YA_REGISTRADA", "SIN_TRABAJADOR", "ERROR");
        assertThat(r.filas().get(0).horasExtra()).isEqualByComparingTo("0");
        verify(asistenciaRepository, never()).save(any());
    }

    @Test
    void importarGuardaNuevasYUnaMarcaSinTocarLasRegistradas() throws Exception {
        preparar();

        ImportacionZlinkDTO r = service.importar(1L, archivo());

        assertThat(r.guardadas()).isEqualTo(3);
        ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistenciaRepository, times(3)).save(captor.capture());
        Asistencia unaMarca = captor.getAllValues().get(2);
        assertThat(unaMarca.getTrabajadorId()).isEqualTo(11L);
        assertThat(unaMarca.getHoraSalida()).isNull();
        assertThat(unaMarca.getHorasTrabajadas()).isEqualByComparingTo("0");
        assertThat(unaMarca.getObservacion()).contains("una sola marcación");
    }

    @Test
    void noPuedeImportarEnOtraEmpresa() throws Exception {
        doThrow(new AccessDeniedAppException("sin acceso")).when(authenticatedUserService).validarAccesoEmpresa(2L);

        assertThatThrownBy(() -> service.importar(2L, archivo())).isInstanceOf(AccessDeniedAppException.class);
        verify(asistenciaRepository, never()).save(any());
    }

    private Trabajador trabajador(Long id, String codigo) {
        Trabajador t = new Trabajador();
        t.setId(id);
        t.setNombres("Nombre" + id);
        t.setApellidos("Apellido");
        t.setCodigoMarcacion(codigo);
        return t;
    }
}
