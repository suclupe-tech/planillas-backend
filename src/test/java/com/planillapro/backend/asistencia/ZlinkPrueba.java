package com.planillapro.backend.asistencia;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;

/** Arma en memoria un reporte con la misma forma que "Primero y último" de Zlink (datos ficticios). */
final class ZlinkPrueba {

    private final XSSFWorkbook libro = new XSSFWorkbook();
    private final Sheet hoja = libro.createSheet("Primero y último");
    private final CellStyle estiloFecha = libro.createCellStyle();
    private final CellStyle estiloHora = libro.createCellStyle();
    private int fila = 2;

    ZlinkPrueba() {
        estiloFecha.setDataFormat(libro.createDataFormat().getFormat("YYYY-MM-DD"));
        estiloHora.setDataFormat(libro.createDataFormat().getFormat("HH:MM"));
        hoja.createRow(0).createCell(0).setCellValue("Primero y último(20261201-20261218)");
        hoja.addMergedRegion(new CellRangeAddress(0, 0, 0, 8));
        String[] titulos = {"ID de persona", "Nombre de la persona", "Departamento", "Fecha", "Día de la semana",
                "Primera perforación", "Última perforación", "Número de perforaciones", "Horas reales de trabajo"};
        Row r = hoja.createRow(1);
        for (int i = 0; i < titulos.length; i++) r.createCell(i).setCellValue(titulos[i]);
    }

    ZlinkPrueba marca(String codigo, String fecha, String primera, String ultima, int marcas) {
        Row r = hoja.createRow(fila++);
        r.createCell(0).setCellValue(codigo);
        r.createCell(1).setCellValue("Persona " + codigo);
        r.createCell(2).setCellValue("produccion");
        var f = r.createCell(3);
        f.setCellValue(LocalDate.parse(fecha).atStartOfDay());
        f.setCellStyle(estiloFecha);
        r.createCell(4).setCellValue("Lun");
        hora(r, 5, primera);
        hora(r, 6, ultima);
        r.createCell(7).setCellValue(String.valueOf(marcas));
        return this;
    }

    private void hora(Row r, int col, String hora) {
        var c = r.createCell(col);
        LocalTime t = LocalTime.parse(hora);
        c.setCellValue(t.toSecondOfDay() / 86_400.0);
        c.setCellStyle(estiloHora);
    }

    byte[] bytes() throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            libro.write(out);
            libro.close();
            return out.toByteArray();
        }
    }
}
