package com.planillapro.backend.asistencia;

import com.planillapro.backend.shared.exception.BusinessException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lee el reporte "Primero y último" que exporta ZKBio Zlink: una fila por persona y día
 * con la primera y la última marcación. Las columnas se ubican por su título, no por posición.
 */
public final class LectorZlink {

    public static final int MAXIMO_FILAS = 10_000;

    static final String COL_CODIGO = "id de persona";
    static final String COL_NOMBRE = "nombre de la persona";
    static final String COL_FECHA = "fecha";
    static final String COL_PRIMERA = "primera perforacion";
    static final String COL_ULTIMA = "ultima perforacion";
    static final String COL_MARCAS = "numero de perforaciones";

    private static final List<DateTimeFormatter> FORMATOS_FECHA = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ofPattern("uuuu/M/d"),
            DateTimeFormatter.ofPattern("d-M-uuuu")
    );

    /** Una fila del reporte. error != null si no se pudo leer. */
    public record Fila(int numero, String codigo, String nombre, LocalDate fecha,
                       LocalTime primera, LocalTime ultima, Integer marcas, String error) {
    }

    private LectorZlink() {
    }

    public static List<Fila> leer(InputStream contenido) {
        try (Workbook libro = WorkbookFactory.create(contenido)) {
            if (libro.getNumberOfSheets() == 0) {
                throw new BusinessException("El archivo no tiene hojas");
            }
            return leer(libro.getSheetAt(0));
        } catch (IOException | RuntimeException e) {
            if (e instanceof BusinessException be) {
                throw be;
            }
            throw new BusinessException("No se pudo leer el archivo. Sube el Excel (.xlsx) exportado desde Zlink");
        }
    }

    static List<Fila> leer(Sheet hoja) {
        DataFormatter formato = new DataFormatter(Locale.ROOT);

        int filaTitulos = -1;
        Map<String, Integer> columnas = new HashMap<>();
        for (int r = hoja.getFirstRowNum(); r <= Math.min(hoja.getLastRowNum(), 10) && filaTitulos < 0; r++) {
            Row row = hoja.getRow(r);
            if (row == null) continue;
            Map<String, Integer> encontradas = new HashMap<>();
            for (Cell c : row) {
                encontradas.put(normalizar(formato.formatCellValue(c)), c.getColumnIndex());
            }
            if (encontradas.containsKey(COL_CODIGO) && encontradas.containsKey(COL_FECHA)) {
                filaTitulos = r;
                columnas = encontradas;
            }
        }

        for (String requerida : List.of(COL_CODIGO, COL_FECHA, COL_PRIMERA, COL_ULTIMA)) {
            if (!columnas.containsKey(requerida)) {
                throw new BusinessException("El archivo no parece el reporte \"Primero y último\" de Zlink: "
                        + "falta la columna \"" + titulo(requerida) + "\"");
            }
        }

        List<Fila> filas = new ArrayList<>();
        for (int r = filaTitulos + 1; r <= hoja.getLastRowNum(); r++) {
            Row row = hoja.getRow(r);
            if (row == null) continue;

            String codigo = texto(row, columnas.get(COL_CODIGO), formato);
            String fechaTexto = texto(row, columnas.get(COL_FECHA), formato);
            if (codigo.isEmpty() && fechaTexto.isEmpty()) continue;

            if (filas.size() >= MAXIMO_FILAS) {
                throw new BusinessException("El archivo tiene más de " + MAXIMO_FILAS + " filas. Divídelo por fechas");
            }

            int numero = r + 1;
            String nombre = columnas.containsKey(COL_NOMBRE) ? texto(row, columnas.get(COL_NOMBRE), formato) : "";
            try {
                if (codigo.isEmpty()) throw new IllegalArgumentException("Falta el ID de persona");
                LocalDate fecha = fecha(row.getCell(columnas.get(COL_FECHA)), formato);
                LocalTime primera = hora(row.getCell(columnas.get(COL_PRIMERA)), formato);
                LocalTime ultima = hora(row.getCell(columnas.get(COL_ULTIMA)), formato);
                if (primera == null) throw new IllegalArgumentException("Falta la primera marcación");
                Integer marcas = columnas.containsKey(COL_MARCAS)
                        ? entero(texto(row, columnas.get(COL_MARCAS), formato)) : null;
                filas.add(new Fila(numero, codigo, nombre, fecha, primera, ultima, marcas, null));
            } catch (IllegalArgumentException | DateTimeParseException | IllegalStateException e) {
                String motivo = e instanceof IllegalArgumentException && e.getMessage() != null
                        ? e.getMessage() : "Fecha u hora con formato no reconocido";
                filas.add(new Fila(numero, codigo, nombre, null, null, null, null, motivo));
            }
        }

        if (filas.isEmpty()) {
            throw new BusinessException("El archivo no tiene marcaciones");
        }
        return filas;
    }

    private static String texto(Row row, int col, DataFormatter formato) {
        Cell c = row.getCell(col);
        return c == null ? "" : formato.formatCellValue(c).trim();
    }

    private static LocalDate fecha(Cell c, DataFormatter formato) {
        if (c == null) throw new IllegalArgumentException("Falta la fecha");
        if (c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getLocalDateTimeCellValue().toLocalDate();
        }
        String t = formato.formatCellValue(c).trim();
        if (t.length() > 10) t = t.substring(0, 10).trim();
        for (DateTimeFormatter f : FORMATOS_FECHA) {
            try {
                return LocalDate.parse(t, f);
            } catch (DateTimeParseException ignorar) {
                // probar el siguiente formato
            }
        }
        throw new IllegalArgumentException("Fecha no reconocida: " + t);
    }

    private static LocalTime hora(Cell c, DataFormatter formato) {
        if (c == null) return null;
        if (c.getCellType() == CellType.NUMERIC) {
            double fraccion = c.getNumericCellValue() % 1;
            int segundos = (int) Math.round(fraccion * 86_400) % 86_400;
            return LocalTime.ofSecondOfDay(segundos).withSecond(0);
        }
        String t = formato.formatCellValue(c).trim();
        if (t.isEmpty() || t.equals("-")) return null;
        if (t.length() > 8 && t.contains(" ")) t = t.substring(t.lastIndexOf(' ') + 1);
        String[] partes = t.split(":");
        if (partes.length < 2) throw new IllegalArgumentException("Hora no reconocida: " + t);
        return LocalTime.of(Integer.parseInt(partes[0].trim()), Integer.parseInt(partes[1].trim()));
    }

    private static Integer entero(String t) {
        try {
            return t.isEmpty() ? null : (int) Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String normalizar(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim()
                .replaceAll("\\s+", " ");
    }

    private static String titulo(String columna) {
        return switch (columna) {
            case COL_CODIGO -> "ID de persona";
            case COL_FECHA -> "Fecha";
            case COL_PRIMERA -> "Primera perforación";
            case COL_ULTIMA -> "Última perforación";
            default -> columna;
        };
    }
}
