package com.planillapro.backend.cuenta;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.planillapro.backend.shared.exception.BusinessException;

/**
 * Reglas de toda contraseña que se guarda (alta de usuario, alta de empresa, restablecimiento
 * y cambio propio). Se validan aquí, en el servidor: el formulario solo ayuda a cumplirlas.
 */
public final class PoliticaPassword {

    public static final int MINIMO = 10;
    /** BCrypt solo usa los primeros 72 bytes; más que eso se rechaza en vez de recortarse en silencio. */
    public static final int MAXIMO_BYTES = 72;

    private static final Set<String> COMUNES = Set.of(
            "1234567890", "12345678910", "0123456789", "contrasena1", "contrasena123", "password12",
            "password123", "password1234", "qwerty1234", "qwertyuiop1", "abc1234567", "abcd123456",
            "planillapro1", "planillapro123", "planilla123", "admin12345", "administrador1", "peru123456",
            "bienvenido1", "bienvenido123", "iloveyou12", "1q2w3e4r5t", "aa12345678", "zxcvbnm123");

    private PoliticaPassword() {
    }

    /**
     * Lanza BusinessException con el primer problema encontrado.
     * {@code datosPersonales}: email, nombres y apellidos, que no deben formar parte de la contraseña.
     */
    public static void validar(String password, String... datosPersonales) {
        List<String> problemas = problemas(password, datosPersonales);
        if (!problemas.isEmpty()) {
            throw new BusinessException(problemas.get(0));
        }
    }

    static List<String> problemas(String password, String... datosPersonales) {
        List<String> problemas = new ArrayList<>();
        if (password == null || password.isEmpty()) {
            problemas.add("La contraseña es obligatoria");
            return problemas;
        }
        // Caracteres de control o un emoji partido (surrogate suelto): al pasar a UTF-8 se convertirían
        // en "?" y se guardaría el hash de otra contraseña.
        if (password.codePoints().anyMatch(c -> Character.isISOControl(c) || Character.isSurrogate((char) c)
                || c == 0xFFFD)) {
            problemas.add("La contraseña tiene caracteres no permitidos");
            return problemas;
        }
        if (!password.equals(password.strip())) {
            problemas.add("La contraseña no puede empezar ni terminar con espacios");
        }
        if (password.codePointCount(0, password.length()) < MINIMO) {
            problemas.add("La contraseña debe tener al menos " + MINIMO + " caracteres");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAXIMO_BYTES) {
            problemas.add("La contraseña es demasiado larga (máximo " + MAXIMO_BYTES
                    + " bytes; las tildes y la ñ ocupan 2)");
        }
        if (password.codePoints().noneMatch(Character::isLetter) || password.codePoints().noneMatch(Character::isDigit)) {
            problemas.add("La contraseña debe tener letras y números");
        }

        String simple = simplificar(password);
        if (COMUNES.contains(simple) || simple.chars().distinct().count() <= 2) {
            problemas.add("Esa contraseña es demasiado común. Elige otra");
        }
        for (String dato : datosPersonales) {
            for (String parte : partes(dato)) {
                if (simple.contains(parte)) {
                    problemas.add("La contraseña no puede contener tu nombre ni tu email");
                    return problemas;
                }
            }
        }
        return problemas;
    }

    /** Minúsculas, sin tildes ni espacios: así "Peña" y "pena" cuentan igual. */
    static String simplificar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "");
    }

    /** Partes de 4 o más letras de un dato personal (el usuario del email, cada nombre y apellido). */
    private static List<String> partes(String dato) {
        if (dato == null) {
            return List.of();
        }
        String base = dato.contains("@") ? dato.substring(0, dato.indexOf('@')) : dato;
        String limpio = Normalizer.normalize(base, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        List<String> partes = new ArrayList<>();
        for (String parte : limpio.split("[^\\p{L}\\p{N}]+")) {
            if (parte.length() >= 4) {
                partes.add(parte);
            }
        }
        return partes;
    }
}
