package com.planillapro.backend.asistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.asistencia.dto.AsistenciaRequestDTO;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.horario.CambioHorarioService;
import com.planillapro.backend.horario.FeriadoService;
import com.planillapro.backend.horario.dto.DiaHorarioDTO;
import com.planillapro.backend.horario.dto.FeriadoDTO;
import com.planillapro.backend.horario.dto.HorarioEmpresaDTO;
import com.planillapro.backend.planilla.CategoriaAuditoria;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;

/**
 * Todo lo que cambia horas pagables queda en la auditoría, con quién lo hizo y qué cambió:
 * asistencias, horario y feriados. Contra PostgreSQL real.
 */
@SpringBootTest
@Transactional
class AuditoriaAsistenciaIntegracionTest {

    private static final LocalDate MARTES = LocalDate.of(2026, 11, 10);

    @MockitoBean private AuthenticatedUserService authenticatedUserService;
    @Autowired private AsistenciaService asistencias;
    @Autowired private CambioHorarioService cambioHorario;
    @Autowired private FeriadoService feriados;
    @Autowired private EmpresaRepository empresas;
    @Autowired private TrabajadorRepository trabajadores;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private JdbcTemplate jdbc;

    private Empresa empresa;
    private Trabajador trabajador;
    private Usuario rrhh;

    @BeforeEach
    void datos() {
        empresa = new Empresa();
        empresa.setRuc("20999000699");
        empresa.setRazonSocial("AUDITORIA ASISTENCIA SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa = empresas.save(empresa);

        trabajador = new Trabajador();
        trabajador.setEmpresa(empresa);
        trabajador.setTipoDocumento("DNI");
        trabajador.setNumeroDocumento("70000099");
        trabajador.setNombres("Rosa");
        trabajador.setApellidos("Ficticia Auditoria");
        trabajador.setSueldoBase(new BigDecimal("2400"));
        trabajador.setFechaIngreso(LocalDate.of(2024, 1, 1));
        trabajador = trabajadores.save(trabajador);

        rrhh = new Usuario();
        rrhh.setEmpresa(empresa);
        rrhh.setRol(roles.findByNombre("RRHH").orElseThrow());
        rrhh.setNombres("Pedro");
        rrhh.setApellidos("Ficticio Rrhh");
        rrhh.setEmail("rrhh.auditoria.asistencia@ficticio.pe");
        rrhh.setPassword("x");
        rrhh = usuarios.save(rrhh);
        when(authenticatedUserService.obtenerUsuarioActual()).thenReturn(rrhh);
    }

    private AsistenciaRequestDTO asistencia(LocalTime salida) {
        AsistenciaRequestDTO r = new AsistenciaRequestDTO();
        r.setEmpresaId(empresa.getId());
        r.setTrabajadorId(trabajador.getId());
        r.setFecha(MARTES);
        r.setHoraEntrada(LocalTime.of(8, 0));
        r.setHoraSalida(salida);
        r.setEstado("ASISTIO");
        return r;
    }

    /** Registros de la empresa, del más antiguo al más nuevo: "ACCION | descripción". */
    private List<String> registros() {
        List<String> r = new ArrayList<>();
        for (Map<String, Object> f : jdbc.queryForList(
                "SELECT accion, descripcion, usuario_id FROM auditoria_planilla WHERE empresa_id = ? ORDER BY id",
                empresa.getId())) {
            assertThat(f.get("usuario_id")).isEqualTo(rrhh.getId());
            r.add(f.get("accion") + " | " + f.get("descripcion"));
        }
        return r;
    }

    @Test
    void registrarEditarYEliminarUnaAsistenciaQuedaAuditado() {
        Long id = asistencias.crear(asistencia(LocalTime.of(19, 0))).getId();
        asistencias.actualizar(id, asistencia(LocalTime.of(20, 0)));
        asistencias.actualizar(id, asistencia(LocalTime.of(20, 0)));   // sin cambios: no se registra
        asistencias.eliminar(id);

        assertThat(registros()).containsExactly(
                "CREAR_ASISTENCIA | 10/11/2026: asistió, 08:00–19:00 · 2 h extra",
                "EDITAR_ASISTENCIA | 10/11/2026: salida 19:00 → 20:00; horas extra 2 → 3",
                "ELIMINAR_ASISTENCIA | 10/11/2026: asistió, 08:00–20:00 · 3 h extra");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM auditoria_planilla WHERE empresa_id = ? AND trabajador_id = ?",
                Long.class, empresa.getId(), trabajador.getId())).isEqualTo(3);
    }

    @Test
    void cambiarElHorarioYLosFeriadosQuedaAuditadoConSusEfectos() {
        asistencias.crear(asistencia(LocalTime.of(19, 0)));

        List<DiaHorarioDTO> dias = new ArrayList<>();
        for (int d = 1; d <= 7; d++) {
            dias.add(d >= 6 ? new DiaHorarioDTO(d, BigDecimal.ZERO, 0)
                    : new DiaHorarioDTO(d, new BigDecimal(d == 2 ? "9" : "8"), 60));
        }
        cambioHorario.guardar(empresa.getId(), HorarioEmpresaDTO.pedido(dias, null));
        feriados.crear(empresa.getId(), new FeriadoDTO(null, MARTES, "Aniversario de prueba", false));
        Long feriadoId = jdbc.queryForObject("SELECT id FROM feriado WHERE empresa_id = ?", Long.class, empresa.getId());
        feriados.eliminar(empresa.getId(), feriadoId);

        assertThat(registros()).containsExactly(
                "CREAR_ASISTENCIA | 10/11/2026: asistió, 08:00–19:00 · 2 h extra",
                "CAMBIAR_HORARIO | Rige desde el inicio: Ma 8 h → 9 h, Sá 8 h → descanso · 1 asistencia recalculada",
                "AGREGAR_FERIADO | 10/11/2026 Aniversario de prueba · 1 asistencia recalculada",
                "QUITAR_FERIADO | 10/11/2026 Aniversario de prueba · 1 asistencia recalculada");
        assertThat(CategoriaAuditoria.acciones(CategoriaAuditoria.ASISTENCIA))
                .contains("CAMBIAR_HORARIO", "AGREGAR_FERIADO", "EDITAR_ASISTENCIA", "IMPORTAR_ASISTENCIA");
    }
}
