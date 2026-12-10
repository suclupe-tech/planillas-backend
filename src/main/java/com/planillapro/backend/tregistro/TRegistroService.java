package com.planillapro.backend.tregistro;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.plame.ArchivoPlame;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.Trabajador;
import com.planillapro.backend.trabajador.TrabajadorRepository;

/**
 * Exporta altas y bajas de trabajadores a los archivos de importación del T-Registro.
 * Modo MOVIMIENTOS: ingresos y ceses del mes. Modo ACTIVOS: carga inicial de todos los activos.
 */
@Service
@Transactional(readOnly = true)
public class TRegistroService {

    public static final String MOVIMIENTOS = "MOVIMIENTOS";
    public static final String ACTIVOS = "ACTIVOS";

    private final TrabajadorRepository trabajadorRepository;
    private final EmpresaRepository empresaRepository;
    private final AuthenticatedUserService authenticatedUserService;

    public TRegistroService(TrabajadorRepository trabajadorRepository, EmpresaRepository empresaRepository,
                            AuthenticatedUserService authenticatedUserService) {
        this.trabajadorRepository = trabajadorRepository;
        this.empresaRepository = empresaRepository;
        this.authenticatedUserService = authenticatedUserService;
    }

    record Exportacion(Empresa empresa, TRegistroResumenDTO resumen, String ide, String tra, String per) {
    }

    public TRegistroResumenDTO resumen(String modo, Integer anio, Integer mes) {
        return exportar(modo, anio, mes).resumen();
    }

    public byte[] zip(String modo, Integer anio, Integer mes) {
        Exportacion e = exportar(modo, anio, mes);
        if (e.resumen().altas().isEmpty() && e.resumen().bajas().isEmpty()) {
            throw new BusinessException("No hay altas ni bajas que exportar");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            String ruc = e.empresa().getRuc();
            if (!e.ide().isEmpty()) {
                agregar(zip, ArchivoTRegistro.nombre(ruc, "ide"), e.ide());
                agregar(zip, ArchivoTRegistro.nombre(ruc, "tra"), e.tra());
            }
            agregar(zip, ArchivoTRegistro.nombre(ruc, "per"), e.per());
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el ZIP del T-Registro", ex);
        }
        return bytes.toByteArray();
    }

    public String nombreZip(String modo, Integer anio, Integer mes) {
        Empresa empresa = empresaActual();
        return ACTIVOS.equals(normalizar(modo))
                ? "TREGISTRO_" + empresa.getRuc() + "_ACTIVOS.zip"
                : "TREGISTRO_" + empresa.getRuc() + "_" + anio + String.format("%02d", mes) + ".zip";
    }

    private Exportacion exportar(String modoTexto, Integer anio, Integer mes) {
        String modo = normalizar(modoTexto);
        Empresa empresa = empresaActual();
        List<Trabajador> trabajadores = trabajadorRepository.findByEmpresaId(empresa.getId()).stream()
                .sorted(Comparator.comparing(Trabajador::getNumeroDocumento))
                .toList();

        List<Trabajador> candidatosAlta;
        List<Trabajador> candidatosBaja;
        if (ACTIVOS.equals(modo)) {
            candidatosAlta = trabajadores.stream().filter(t -> "ACTIVO".equals(t.getEstado())).toList();
            candidatosBaja = List.of();
        } else {
            if (anio == null || mes == null || mes < 1 || mes > 12) {
                throw new BusinessException("Indica el año y el mes de los movimientos");
            }
            YearMonth periodo = YearMonth.of(anio, mes);
            candidatosAlta = trabajadores.stream().filter(t -> enMes(t.getFechaIngreso(), periodo)).toList();
            candidatosBaja = trabajadores.stream().filter(t -> enMes(t.getFechaCese(), periodo)).toList();
        }

        List<String> observaciones = new ArrayList<>();
        List<TRegistroResumenDTO.Movimiento> altas = new ArrayList<>();
        List<TRegistroResumenDTO.Movimiento> bajas = new ArrayList<>();
        StringBuilder ide = new StringBuilder();
        StringBuilder tra = new StringBuilder();
        StringBuilder per = new StringBuilder();

        for (Trabajador t : candidatosAlta) {
            List<String> faltan = ArchivoTRegistro.faltantesAlta(t);
            if (!faltan.isEmpty()) {
                observaciones.add(identificar(t) + " no se dio de alta: falta " + String.join(", ", faltan) + ".");
                continue;
            }
            ide.append(ArchivoTRegistro.ide(t));
            tra.append(ArchivoTRegistro.tra(t, empresa.getRegimenLaboral()));
            per.append(ArchivoTRegistro.perAlta(t));
            altas.add(new TRegistroResumenDTO.Movimiento(t.getNumeroDocumento(), nombre(t),
                    t.getFechaIngreso().toString(), t.getOcupacionCodigo()));
        }

        for (Trabajador t : candidatosBaja) {
            String motivo = ArchivoTRegistro.motivoBaja(t.getMotivoCese());
            if (ArchivoPlame.tipoDocumento(t.getTipoDocumento()) == null || motivo == null) {
                observaciones.add(identificar(t) + " no se dio de baja: "
                        + (motivo == null ? "el motivo de cese no tiene equivalente en SUNAT, regístralo a mano"
                                : "tipo de documento no válido") + ".");
                continue;
            }
            per.append(ArchivoTRegistro.perBaja(t));
            bajas.add(new TRegistroResumenDTO.Movimiento(t.getNumeroDocumento(), nombre(t),
                    t.getFechaCese().toString(), t.getMotivoCese()));
        }

        if (!altas.isEmpty()) {
            observaciones.add("Tipo de pago declarado: efectivo. Si pagas por depósito, registra la cuenta en el T-Registro.");
        }

        String ruc = empresa.getRuc();
        List<String> archivos = new ArrayList<>();
        if (!altas.isEmpty()) {
            archivos.add(ArchivoTRegistro.nombre(ruc, "ide"));
            archivos.add(ArchivoTRegistro.nombre(ruc, "tra"));
        }
        if (!altas.isEmpty() || !bajas.isEmpty()) {
            archivos.add(ArchivoTRegistro.nombre(ruc, "per"));
        }

        TRegistroResumenDTO resumen = new TRegistroResumenDTO(modo,
                ACTIVOS.equals(modo) ? null : anio, ACTIVOS.equals(modo) ? null : mes,
                altas, bajas, observaciones, archivos);
        return new Exportacion(empresa, resumen, ide.toString(), tra.toString(), per.toString());
    }

    private Empresa empresaActual() {
        Long empresaId = authenticatedUserService.obtenerEmpresaIdActual();
        authenticatedUserService.validarAccesoEmpresa(empresaId);
        return empresaRepository.findById(empresaId)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa no encontrada"));
    }

    private static String normalizar(String modo) {
        String m = modo == null ? MOVIMIENTOS : modo.trim().toUpperCase();
        if (!MOVIMIENTOS.equals(m) && !ACTIVOS.equals(m)) {
            throw new BusinessException("El modo debe ser MOVIMIENTOS o ACTIVOS");
        }
        return m;
    }

    private static boolean enMes(LocalDate fecha, YearMonth periodo) {
        return fecha != null && YearMonth.from(fecha).equals(periodo);
    }

    private static String nombre(Trabajador t) {
        return t.getApellidos() + ", " + t.getNombres();
    }

    private static String identificar(Trabajador t) {
        return nombre(t) + " (" + t.getTipoDocumento() + " " + t.getNumeroDocumento() + ")";
    }

    private static void agregar(ZipOutputStream zip, String nombre, String contenido) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(contenido.getBytes(StandardCharsets.ISO_8859_1));
        zip.closeEntry();
    }
}
