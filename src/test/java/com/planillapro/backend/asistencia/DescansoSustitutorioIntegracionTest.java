package com.planillapro.backend.asistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Savepoint;
import java.time.LocalDate;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.horario.Feriado;
import com.planillapro.backend.horario.FeriadoRepository;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/** La base de datos y el recálculo por feriado protegen el descanso sustitutorio aunque se salte el formulario. */
@SpringBootTest
@Transactional
class DescansoSustitutorioIntegracionTest {

    private static final LocalDate DOMINGO = LocalDate.of(2026, 11, 15);
    private static final LocalDate MIERCOLES = LocalDate.of(2026, 11, 11);

    @Autowired private EmpresaRepository empresas;
    @Autowired private TrabajadorRepository trabajadores;
    @Autowired private AsistenciaRepository asistencias;
    @Autowired private FeriadoRepository feriados;
    @Autowired private AsistenciaService asistenciaService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;

    private Empresa empresa;
    private Trabajador trabajador;

    @BeforeEach
    void datos() {
        empresa = new Empresa();
        empresa.setRuc("20999000666");
        empresa.setRazonSocial("SUSTITUTO SAC");
        empresa.setRegimenLaboral("GENERAL");
        empresa.setEstado("ACTIVA");
        empresa = empresas.save(empresa);

        trabajador = new Trabajador();
        trabajador.setEmpresa(empresa);
        trabajador.setTipoDocumento("DNI");
        trabajador.setNumeroDocumento("70000066");
        trabajador.setApellidos("Ficticio Sustituto");
        trabajador.setNombres("Raúl");
        trabajador.setSueldoBase(new BigDecimal("2400"));
        trabajador.setFechaIngreso(LocalDate.of(2024, 1, 1));
        trabajador = trabajadores.save(trabajador);
    }

    private Asistencia trabajoEnDescanso(LocalDate fecha, LocalDate sustituto) {
        Asistencia a = new Asistencia();
        a.setEmpresaId(empresa.getId());
        a.setTrabajadorId(trabajador.getId());
        a.setFecha(fecha);
        a.setHorasTrabajadas(new BigDecimal("5"));
        a.setHorasExtra(BigDecimal.ZERO);
        a.setHorasDescanso(new BigDecimal("5"));
        a.setEstado("ASISTIO");
        a.setFechaDescansoSustitutorio(sustituto);
        return asistencias.saveAndFlush(a);
    }

    @Test
    void laBaseDeDatosRechazaUnDiaLibreRepetidoOElMismoDia() throws Exception {
        trabajoEnDescanso(DOMINGO, MIERCOLES);
        Connection conexion = DataSourceUtils.getConnection(dataSource);
        String insertar = "INSERT INTO asistencias (empresa_id, trabajador_id, fecha, estado, horas_trabajadas, horas_extra,"
                + " horas_descanso, fecha_descanso_sustitutorio) VALUES (?, ?, ?, 'ASISTIO', 5, 0, 5, ?)";

        Savepoint punto = conexion.setSavepoint();
        assertThatThrownBy(() -> jdbc.update(insertar, empresa.getId(), trabajador.getId(),
                LocalDate.of(2026, 11, 8), MIERCOLES)).isInstanceOf(DataIntegrityViolationException.class);
        conexion.rollback(punto);

        punto = conexion.setSavepoint();
        assertThatThrownBy(() -> jdbc.update(insertar, empresa.getId(), trabajador.getId(),
                LocalDate.of(2026, 11, 22), LocalDate.of(2026, 11, 22))).isInstanceOf(DataIntegrityViolationException.class);
        conexion.rollback(punto);
    }

    @Test
    void siElDiaLibrePasaASerFeriadoSeQuitaYVuelveElRecargo() {
        Asistencia domingo = trabajoEnDescanso(DOMINGO, MIERCOLES);

        Feriado f = new Feriado();
        f.setEmpresaId(empresa.getId());
        f.setFecha(MIERCOLES);
        f.setNombre("Aniversario ficticio");
        feriados.saveAndFlush(f);
        int cambiadas = asistenciaService.recalcularFecha(empresa.getId(), MIERCOLES);

        assertThat(cambiadas).isEqualTo(1);
        assertThat(asistencias.findById(domingo.getId()).orElseThrow().getFechaDescansoSustitutorio()).isNull();
    }
}
