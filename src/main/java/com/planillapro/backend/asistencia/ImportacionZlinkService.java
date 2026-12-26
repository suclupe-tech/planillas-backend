package com.planillapro.backend.asistencia;

import com.planillapro.backend.periodo.PlanillasDesactualizadas;
import com.planillapro.backend.asistencia.dto.ImportacionZlinkDTO;
import com.planillapro.backend.horario.HorarioEmpresaService;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Importa el reporte "Primero y último" de ZKBio Zlink. Une cada fila con el trabajador
 * por su código de marcación y calcula horas con el horario de la empresa.
 * Nunca sobrescribe asistencias ya registradas.
 */
@Service
public class ImportacionZlinkService {

    static final String NUEVA = "NUEVA";
    static final String UNA_MARCA = "UNA_MARCA";
    static final String YA_REGISTRADA = "YA_REGISTRADA";
    static final String SIN_TRABAJADOR = "SIN_TRABAJADOR";
    static final String ERROR = "ERROR";

    private static final BigDecimal[] SIN_HORAS = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};

    private static final long TAMANO_MAXIMO = 5L * 1024 * 1024;

    private final AsistenciaRepository asistenciaRepository;
    private final TrabajadorRepository trabajadorRepository;
    private final HorarioEmpresaService horarioEmpresaService;
    private final AuthenticatedUserService authenticatedUserService;
    private final AuditoriaAsistencia auditoria;
    private final PlanillasDesactualizadas planillas;

    public ImportacionZlinkService(AsistenciaRepository asistenciaRepository,
                                   TrabajadorRepository trabajadorRepository,
                                   HorarioEmpresaService horarioEmpresaService,
                                   AuthenticatedUserService authenticatedUserService,
                                   AuditoriaAsistencia auditoria,
                                   PlanillasDesactualizadas planillas) {
        this.planillas = planillas;
        this.asistenciaRepository = asistenciaRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.horarioEmpresaService = horarioEmpresaService;
        this.authenticatedUserService = authenticatedUserService;
        this.auditoria = auditoria;
    }

    public ImportacionZlinkDTO vistaPrevia(Long empresaId, MultipartFile archivo) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);
        return analizar(empresaId, leer(archivo), false);
    }

    @Transactional
    public ImportacionZlinkDTO importar(Long empresaId, MultipartFile archivo) {
        authenticatedUserService.validarAccesoEmpresa(empresaId);
        ImportacionZlinkDTO r = analizar(empresaId, leer(archivo), true);
        auditoria.importada(empresaId, r.guardadas(), r.unaMarca(), r.yaRegistradas(), r.sinTrabajador(),
                r.errores(), r.horasExtra(), r.horasDescanso());
        List<java.time.LocalDate> fechas = r.filas().stream()
                .filter(f -> NUEVA.equals(f.estado()) || UNA_MARCA.equals(f.estado()))
                .map(ImportacionZlinkDTO.Fila::fecha).sorted().toList();
        if (!fechas.isEmpty()) {
            java.time.LocalDate desde = fechas.get(0), hasta = fechas.get(fechas.size() - 1);
            planillas.marcar(empresaId, null, desde, hasta, "se importaron asistencias del huellero "
                    + PlanillasDesactualizadas.rango(desde, hasta));
        }
        return r;
    }

    ImportacionZlinkDTO analizar(Long empresaId, List<LectorZlink.Fila> filas, boolean guardar) {
        Map<String, Trabajador> porCodigo = trabajadorRepository.findByEmpresaId(empresaId).stream()
                .filter(t -> t.getCodigoMarcacion() != null)
                .collect(Collectors.toMap(Trabajador::getCodigoMarcacion, Function.identity(), (a, b) -> a));

        Set<String> vistas = new HashSet<>();
        List<ImportacionZlinkDTO.Fila> resultado = new ArrayList<>();
        int nuevas = 0, unaMarca = 0, ya = 0, sin = 0, errores = 0, guardadas = 0;
        BigDecimal totalExtra = BigDecimal.ZERO;
        BigDecimal totalDescanso = BigDecimal.ZERO;

        for (LectorZlink.Fila f : filas) {
            if (f.error() != null) {
                resultado.add(fila(f, null, null, null, ERROR, f.error()));
                errores++;
                continue;
            }

            Trabajador t = porCodigo.get(f.codigo());
            if (t == null) {
                resultado.add(fila(f, null, null, null, SIN_TRABAJADOR,
                        "Asigna el código " + f.codigo() + " a un trabajador en Trabajadores"));
                sin++;
                continue;
            }

            if (!vistas.add(f.codigo() + "|" + f.fecha())) {
                resultado.add(fila(f, t, null, null, ERROR, "Fila repetida en el archivo"));
                errores++;
                continue;
            }

            if (asistenciaRepository.existsByTrabajadorIdAndFecha(t.getId(), f.fecha())) {
                resultado.add(fila(f, t, null, null, YA_REGISTRADA, "Ya tiene asistencia ese día; no se modifica"));
                ya++;
                continue;
            }

            boolean una = f.ultima() == null || !f.ultima().isAfter(f.primera())
                    || (f.marcas() != null && f.marcas() < 2);

            Asistencia a = new Asistencia();
            a.setEmpresaId(empresaId);
            a.setTrabajadorId(t.getId());
            a.setFecha(f.fecha());
            a.setHoraEntrada(f.primera());
            a.setEstado("ASISTIO");

            if (una) {
                a.setHorasTrabajadas(BigDecimal.ZERO);
                a.setHorasExtra(BigDecimal.ZERO);
                a.setHorasDescanso(BigDecimal.ZERO);
                a.setObservacion("Importado de Zlink: una sola marcación, falta la salida");
                resultado.add(fila(f, t, null, SIN_HORAS, UNA_MARCA,
                        "Una sola marcación: se guarda la entrada y la salida queda pendiente"));
                unaMarca++;
            } else {
                BigDecimal[] horas = AsistenciaService.calcularHoras(
                        f.primera(), f.ultima(), horarioEmpresaService.diaDe(empresaId, f.fecha()));
                a.setHoraSalida(f.ultima());
                a.setHorasTrabajadas(horas[0]);
                a.setHorasExtra(horas[1]);
                a.setHorasDescanso(horas[2]);
                a.setObservacion("Importado de Zlink");
                resultado.add(fila(f, t, f.ultima(), horas, NUEVA, null));
                totalExtra = totalExtra.add(horas[1]);
                totalDescanso = totalDescanso.add(horas[2]);
                nuevas++;
            }

            if (guardar) {
                asistenciaRepository.save(a);
                guardadas++;
            }
        }

        return new ImportacionZlinkDTO(filas.size(), nuevas, unaMarca, ya, sin, errores, guardadas,
                totalExtra, totalDescanso, resultado);
    }

    private ImportacionZlinkDTO.Fila fila(LectorZlink.Fila f, Trabajador t, LocalTime salida,
                                         BigDecimal[] horas, String estado, String detalle) {
        LocalDate fecha = f.fecha();
        return new ImportacionZlinkDTO.Fila(
                f.numero(), f.codigo(), f.nombre(),
                t == null ? null : t.getId(),
                t == null ? null : t.getNombres() + " " + t.getApellidos(),
                fecha, f.primera(), salida != null || UNA_MARCA.equals(estado) ? salida : f.ultima(),
                horas == null ? null : horas[0], horas == null ? null : horas[1],
                horas == null ? null : horas[2], estado, detalle);
    }

    private List<LectorZlink.Fila> leer(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new BusinessException("Selecciona el archivo de Zlink");
        }
        if (archivo.getSize() > TAMANO_MAXIMO) {
            throw new BusinessException("El archivo supera 5 MB");
        }
        try (InputStream in = archivo.getInputStream()) {
            return LectorZlink.leer(in);
        } catch (IOException e) {
            throw new BusinessException("No se pudo leer el archivo");
        }
    }
}
