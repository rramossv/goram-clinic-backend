package com.goram.clinic.common;

import java.util.regex.Pattern;

// Logos y firmas se guardan como data URL en la base (son imagenes chicas que
// el navegador ya reduce antes de subir) mientras no haya almacenamiento S3.
public final class ImagenDataUrl {

    // ~300 KB de imagen en base64; el navegador las manda en ~30-80 KB
    public static final int MAX_CARACTERES = 400_000;

    private static final Pattern FORMATO = Pattern.compile("^data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$");

    private ImagenDataUrl() {
    }

    /** null o vacio = quitar la imagen. */
    public static String validar(String valor, String que) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        if (valor.length() > MAX_CARACTERES) {
            throw new BadRequestException("La imagen de " + que + " es demasiado grande (máximo 300 KB)");
        }
        if (!FORMATO.matcher(valor).matches()) {
            throw new BadRequestException("La imagen de " + que + " debe ser PNG, JPG o WEBP");
        }
        return valor;
    }
}
