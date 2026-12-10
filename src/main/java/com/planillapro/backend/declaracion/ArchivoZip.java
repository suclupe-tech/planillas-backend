package com.planillapro.backend.declaracion;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Empaqueta archivos de texto en un ZIP. Los sistemas de SUNAT y AFPnet esperan ISO-8859-1. */
public final class ArchivoZip {

    private ArchivoZip() {
    }

    /** @param archivos nombre → contenido, en el orden en que deben quedar. */
    public static byte[] crear(Map<String, String> archivos) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> archivo : archivos.entrySet()) {
                zip.putNextEntry(new ZipEntry(archivo.getKey()));
                zip.write(archivo.getValue().getBytes(StandardCharsets.ISO_8859_1));
                zip.closeEntry();
            }
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el archivo ZIP", ex);
        }
        return bytes.toByteArray();
    }
}
