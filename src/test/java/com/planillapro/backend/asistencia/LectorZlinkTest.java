package com.planillapro.backend.asistencia;

import com.planillapro.backend.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LectorZlinkTest {

    @Test
    void leeElReportePrimeroYUltimo() throws Exception {
        byte[] excel = new ZlinkPrueba()
                .marca("000101", "2026-12-07", "07:46", "19:03", 2)
                .marca("000102", "2026-12-07", "08:05", "08:05", 1)
                .bytes();

        List<LectorZlink.Fila> filas = LectorZlink.leer(new ByteArrayInputStream(excel));

        assertThat(filas).hasSize(2);
        LectorZlink.Fila f = filas.get(0);
        assertThat(f.numero()).isEqualTo(3);
        assertThat(f.codigo()).isEqualTo("000101");
        assertThat(f.fecha()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(f.primera()).isEqualTo(LocalTime.of(7, 46));
        assertThat(f.ultima()).isEqualTo(LocalTime.of(19, 3));
        assertThat(f.marcas()).isEqualTo(2);
        assertThat(f.error()).isNull();
        assertThat(filas.get(1).marcas()).isEqualTo(1);
    }

    @Test
    void rechazaUnExcelQueNoEsDeZlink() throws Exception {
        var libro = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
        libro.createSheet("Hoja1").createRow(0).createCell(0).setCellValue("Nombre");
        var out = new java.io.ByteArrayOutputStream();
        libro.write(out);

        assertThatThrownBy(() -> LectorZlink.leer(new ByteArrayInputStream(out.toByteArray())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Primero y último");
    }

    @Test
    void rechazaUnArchivoQueNoEsExcel() {
        assertThatThrownBy(() -> LectorZlink.leer(new ByteArrayInputStream("hola".getBytes())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("No se pudo leer");
    }

    @Test
    void normalizaTitulosConTildesYMayusculas() {
        assertThat(LectorZlink.normalizar("  Última  Perforación ")).isEqualTo("ultima perforacion");
    }
}
