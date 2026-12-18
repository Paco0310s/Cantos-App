package com.pacosotelo.coro.tools;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Utilidades compartidas de normalización de texto para búsquedas y filtros.
 */
public final class TextoHelper {

    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("[\\p{InCombiningDiacriticalMarks}]");

    private TextoHelper() {
    }

    @NonNull
    public static String quitaDiacriticos(@Nullable String texto) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        String normalized = Normalizer.normalize(texto, Normalizer.Form.NFD);
        return DIACRITICS_PATTERN.matcher(normalized).replaceAll("");
    }

    @NonNull
    public static String normalizarBusqueda(@Nullable String texto) {
        if (texto == null) {
            return "";
        }
        return quitaDiacriticos(texto.trim().toLowerCase(Locale.ROOT));
    }

    public static <T> void ordenarPorNombre(@Nullable List<T> lista, @NonNull Function<T, String> extractor) {
        if (lista == null || lista.size() < 2) return;
        lista.sort((a, b) -> {
            String rawA = a != null ? extractor.apply(a) : null;
            String rawB = b != null ? extractor.apply(b) : null;
            String n1 = rawA != null ? rawA : "";
            String n2 = rawB != null ? rawB : "";
            return n1.compareToIgnoreCase(n2);
        });
    }
}
