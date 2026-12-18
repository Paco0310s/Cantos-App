package com.pacosotelo.coro.tools;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser, detector, transportador y conversor para formato ChordPro.
 * <p>
 * Soporta cifrado latino ({@code DO}, {@code SOLm7}, {@code Do}) y americano ({@code C}, {@code Gm7},
 * {@code G/B}), respetando la notación de cada acorde al transponer. Coexiste con el formato clásico
 * de comillas simples ({@code 'DO'}) sin confundir directivas entre corchetes como {@code [CORO]}.
 */
public final class ChordProHelper {

    public enum TipoLinea {
        VACIA,
        DIRECTIVA,
        LETRA
    }

    public static final class Segmento {
        @NonNull
        public final String acorde;
        @NonNull
        public final String texto;

        public Segmento(@NonNull String acorde, @NonNull String texto) {
            this.acorde = acorde;
            this.texto = texto;
        }
    }

    public static final class Linea {
        @NonNull
        public final TipoLinea tipo;
        @NonNull
        public final String directiva;
        @NonNull
        public final List<Segmento> segmentos;
        public final boolean enCoro;

        public Linea(@NonNull TipoLinea tipo, @NonNull String directiva,
                     @NonNull List<Segmento> segmentos, boolean enCoro) {
            this.tipo = tipo;
            this.directiva = directiva;
            this.segmentos = segmentos;
            this.enCoro = enCoro;
        }

        public boolean tieneAcordes() {
            for (Segmento s : segmentos) {
                if (!s.acorde.isEmpty()) return true;
            }
            return false;
        }
    }

    public static final class ParDosLineas {
        @NonNull
        public final String acordes;
        @NonNull
        public final String letra;

        public ParDosLineas(@NonNull String acordes, @NonNull String letra) {
            this.acordes = acordes;
            this.letra = letra;
        }
    }

    private enum Notacion {
        LATINA_MAYUS,
        LATINA_TITULO,
        AMERICANA
    }

    private static final String[] ESCALA_LATINA_MAYUS = {
            "DO", "DO#", "RE", "MIb", "MI", "FA", "FA#", "SOL", "SOL#", "LA", "SIb", "SI"
    };
    private static final String[] ESCALA_LATINA_TITULO = {
            "Do", "Do#", "Re", "Mib", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "Sib", "Si"
    };
    private static final String[] ESCALA_AMERICANA = {
            "C", "C#", "D", "Eb", "E", "F", "F#", "G", "G#", "A", "Bb", "B"
    };

    private static final Map<String, Integer> INDICE_NOTA;

    static {
        Map<String, Integer> m = new HashMap<>();
        // Latino (claves en mayúsculas)
        m.put("DO", 0);  m.put("DO#", 1);  m.put("SI#", 0);
        m.put("REB", 1); m.put("RE", 2);   m.put("RE#", 3);
        m.put("MIB", 3); m.put("MI", 4);   m.put("MI#", 5);  m.put("FAB", 4);
        m.put("FA", 5);  m.put("FA#", 6);
        m.put("SOLB", 6); m.put("SOL", 7); m.put("SOL#", 8);
        m.put("LAB", 8); m.put("LA", 9);   m.put("LA#", 10);
        m.put("SIB", 10); m.put("SI", 11); m.put("DOB", 11);
        // Americano
        m.put("C", 0);  m.put("C#", 1);  m.put("B#", 0);
        m.put("DB", 1); m.put("D", 2);   m.put("D#", 3);
        m.put("EB", 3); m.put("E", 4);   m.put("E#", 5);  m.put("FB", 4);
        m.put("F", 5);  m.put("F#", 6);
        m.put("GB", 6); m.put("G", 7);   m.put("G#", 8);
        m.put("AB", 8); m.put("A", 9);   m.put("A#", 10);
        m.put("BB", 10); m.put("B", 11); m.put("CB", 11);
        INDICE_NOTA = Collections.unmodifiableMap(m);
    }

    private static final String LATIN_ROOT = "(?:SOL|DO|RE|MI|FA|LA|SI|Sol|Do|Re|Mi|Fa|La|Si)";
    private static final String ROOT = "(?:" + LATIN_ROOT + "|[A-G])";
    private static final String ACCIDENTAL = "(?:#|b)?";
    private static final String QUALITY_ATOM = "(?:maj|min|dim|aug|sus|add|b5|#5|b9|#9|#11|b13|m|M|\\+|°|[0-9])";
    private static final String QUALITY = "(?:" + QUALITY_ATOM + "|\\(" + QUALITY_ATOM + "+\\))*";

    private static final Pattern PATTERN_NO_CHORD = Pattern.compile("^N\\.?C\\.?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern FULL_CHORD_PATTERN = Pattern.compile(
            "^(" + ROOT + ")(" + ACCIDENTAL + ")(" + QUALITY + ")(?:/(" + ROOT + ")(" + ACCIDENTAL + "))?$"
    );

    public static final Pattern PATTERN_BRACKET = Pattern.compile("\\[([^\\]\\r\\n]+)\\]");
    public static final Pattern PATTERN_CURLY_DIRECTIVE = Pattern.compile("\\{([^}\\r\\n]+)\\}");
    private static final Pattern PATTERN_QUOTE = Pattern.compile("'([^'\\r\\n]+)'");
    private static final Pattern PATTERN_KNOWN_DIRECTIVE_LINE = Pattern.compile(
            "(?im)^[ \\t]*\\{[ \\t]*(?:t|title|st|subtitle|artist|a|composer|key|k|tempo|time|capo|"
                    + "c|comment|ci|comment_italic|cb|comment_box|"
                    + "soc|start_of_chorus|eoc|end_of_chorus|"
                    + "sov|start_of_verse|eov|end_of_verse|"
                    + "sob|start_of_bridge|eob|end_of_bridge)(?:[ \\t]*:[^}\\r\\n]*)?[ \\t]*\\}[ \\t]*$"
    );
    private static final Pattern PATTERN_LINE_DIRECTIVE_LABEL = Pattern.compile(
            "(?i)^[ \\t]*(?:\\[(?:[^\\]]+)\\]|\\((?:[^\\)]+)\\)|"
                    + "(?:INTRO|CORO|ESTROFA|PUENTE|OUTRO|FINAL|SOLO|INTERLUDIO|PRE-?CORO|VERSO|ESTRIBILLO|BIS)\\b.*):?[ \\t]*$"
    );

    private ChordProHelper() {
    }

    public static boolean esAcordeValido(@Nullable String candidato) {
        if (candidato == null) return false;
        String trimmed = candidato.trim();
        if (trimmed.isEmpty()) return false;
        return PATTERN_NO_CHORD.matcher(trimmed).matches()
                || FULL_CHORD_PATTERN.matcher(trimmed).matches();
    }

    public static boolean esNotacionAmericana(@Nullable String acorde) {
        if (acorde == null) return false;
        Matcher m = FULL_CHORD_PATTERN.matcher(acorde.trim());
        return m.matches() && m.group(1) != null && m.group(1).length() == 1;
    }

    @NonNull
    public static String[] getEscalaAmericana() {
        return ESCALA_AMERICANA.clone();
    }

    @NonNull
    public static String extraerRaiz(@Nullable String acorde) {
        if (acorde == null) return "";
        Matcher m = FULL_CHORD_PATTERN.matcher(acorde.trim());
        if (!m.matches() || m.group(1) == null) return "";
        String acc = m.group(2) != null ? m.group(2) : "";
        return m.group(1) + acc;
    }

    /**
     * Detecta si un texto está escrito en formato ChordPro (al menos un acorde válido en {@code [...]}
     * o una directiva estándar en {@code {...}}).
     */
    public static boolean esChordPro(@Nullable String texto) {
        if (texto == null || texto.isEmpty()) return false;
        if (texto.indexOf('[') >= 0) {
            Matcher m = PATTERN_BRACKET.matcher(texto);
            while (m.find()) {
                if (esAcordeValido(m.group(1))) {
                    return true;
                }
            }
        }
        return texto.indexOf('{') >= 0 && PATTERN_KNOWN_DIRECTIVE_LINE.matcher(texto).find();
    }

    /**
     * Devuelve el índice cromático (0 = DO/C, ..., 11 = SI/B) de una nota base, o {@code -1} si no aplica.
     */
    public static int indiceNota(@Nullable String notaConAlteracion) {
        if (notaConAlteracion == null || notaConAlteracion.trim().isEmpty()) return -1;
        String key = notaConAlteracion.trim().toUpperCase(Locale.ROOT);
        Integer idx = INDICE_NOTA.get(key);
        return idx != null ? idx : -1;
    }

    /**
     * Transpone un acorde individual {@code delta} semitonos, conservando su notación (latina o americana),
     * sufijo (ej. {@code m7}, {@code sus4}) y bajo tras barra (ej. {@code G/B}).
     */
    @NonNull
    public static String transponerAcorde(@Nullable String acorde, int delta) {
        if (acorde == null) return "";
        String trimmed = acorde.trim();
        if (PATTERN_NO_CHORD.matcher(trimmed).matches()) {
            return trimmed;
        }
        Matcher m = FULL_CHORD_PATTERN.matcher(trimmed);
        if (!m.matches()) {
            return acorde;
        }
        int shift = ((delta % 12) + 12) % 12;
        if (shift == 0) {
            return trimmed;
        }

        String root = m.group(1);
        String acc = m.group(2) != null ? m.group(2) : "";
        String quality = m.group(3) != null ? m.group(3) : "";
        String bassRoot = m.group(4);
        String bassAcc = m.group(5) != null ? m.group(5) : "";

        String nuevaRaiz = transponerRaiz(root, acc, shift);
        if (nuevaRaiz == null) {
            return acorde;
        }

        StringBuilder sb = new StringBuilder();
        sb.append(nuevaRaiz).append(quality);
        if (bassRoot != null) {
            String nuevoBajo = transponerRaiz(bassRoot, bassAcc, shift);
            sb.append('/').append(nuevoBajo != null ? nuevoBajo : (bassRoot + bassAcc));
        }
        return sb.toString();
    }

    @Nullable
    private static String transponerRaiz(@Nullable String root, @NonNull String acc, int shift) {
        if (root == null) return null;
        int idx = indiceNota(root + acc);
        if (idx == -1) return null;
        int nuevoIdx = (idx + shift) % 12;
        Notacion notacion = detectarNotacion(root);
        switch (notacion) {
            case AMERICANA:
                return ESCALA_AMERICANA[nuevoIdx];
            case LATINA_TITULO:
                return ESCALA_LATINA_TITULO[nuevoIdx];
            case LATINA_MAYUS:
            default:
                return ESCALA_LATINA_MAYUS[nuevoIdx];
        }
    }

    private static Notacion detectarNotacion(@NonNull String root) {
        if (root.length() == 1) {
            return Notacion.AMERICANA;
        }
        return Character.isLowerCase(root.charAt(1)) ? Notacion.LATINA_TITULO : Notacion.LATINA_MAYUS;
    }

    /**
     * Transpone todos los acordes válidos dentro de {@code [...]} y directivas {@code {key: ...}}
     * en un texto ChordPro.
     */
    @NonNull
    public static String transponerTexto(@Nullable String texto, int delta) {
        if (texto == null || texto.isEmpty()) return "";
        int shift = ((delta % 12) + 12) % 12;
        if (shift == 0) return texto;

        Matcher m = PATTERN_BRACKET.matcher(texto);
        StringBuffer sb = new StringBuffer(texto.length());
        while (m.find()) {
            String inner = m.group(1);
            if (inner != null && esAcordeValido(inner)) {
                m.appendReplacement(sb, Matcher.quoteReplacement("[" + transponerAcorde(inner, shift) + "]"));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(sb);

        // También actualizar {key: ...} / {k: ...} si existe
        Matcher mk = PATTERN_CURLY_DIRECTIVE.matcher(sb.toString());
        StringBuffer sbFinal = new StringBuffer(sb.length());
        while (mk.find()) {
            String inner = mk.group(1);
            int colon = inner != null ? inner.indexOf(':') : -1;
            if (colon > 0) {
                String name = inner.substring(0, colon).trim().toLowerCase(Locale.ROOT);
                if ("key".equals(name) || "k".equals(name)) {
                    String val = inner.substring(colon + 1).trim();
                    if (esAcordeValido(val)) {
                        String keyName = inner.substring(0, colon).trim();
                        mk.appendReplacement(sbFinal, Matcher.quoteReplacement(
                                "{" + keyName + ": " + transponerAcorde(val, shift) + "}"
                        ));
                        continue;
                    }
                }
            }
            mk.appendReplacement(sbFinal, Matcher.quoteReplacement(mk.group(0)));
        }
        mk.appendTail(sbFinal);
        return sbFinal.toString();
    }

    @Nullable
    public static String obtenerPrimerAcorde(@Nullable String texto) {
        if (texto == null || texto.isEmpty()) return null;
        Matcher m = PATTERN_BRACKET.matcher(texto);
        while (m.find()) {
            String inner = m.group(1);
            if (inner != null && esAcordeValido(inner) && !PATTERN_NO_CHORD.matcher(inner.trim()).matches()) {
                return inner.trim();
            }
        }
        return null;
    }

    /**
     * Devuelve el texto sin acordes {@code [acorde]}, omitiendo líneas que solo contenían acordes
     * y manteniendo etiquetas de directivas visibles (ej. {@code CORO}, comentarios).
     */
    @NonNull
    public static String quitarAcordes(@Nullable String texto) {
        List<Linea> lineas = parse(texto);
        StringBuilder sb = new StringBuilder();
        boolean prevVacia = false;
        for (Linea linea : lineas) {
            if (linea.tipo == TipoLinea.VACIA) {
                if (sb.length() > 0 && !prevVacia) {
                    sb.append('\n');
                    prevVacia = true;
                }
                continue;
            }
            if (linea.tipo == TipoLinea.DIRECTIVA) {
                if (!linea.directiva.isEmpty()) {
                    sb.append(linea.directiva).append('\n');
                    prevVacia = false;
                }
                continue;
            }
            StringBuilder raw = new StringBuilder();
            for (Segmento s : linea.segmentos) {
                raw.append(s.texto);
            }
            String plain = raw.toString();
            if (linea.tieneAcordes() && plain.trim().isEmpty()) {
                continue;
            }
            sb.append(plain).append('\n');
            prevVacia = false;
        }
        int end = sb.length();
        while (end > 0 && sb.charAt(end - 1) == '\n') {
            end--;
        }
        return sb.substring(0, end);
    }

    @NonNull
    public static List<Linea> parse(@Nullable String texto) {
        List<Linea> resultado = new ArrayList<>();
        if (texto == null || texto.isEmpty()) return resultado;

        String[] rawLines = texto.split("\\r?\\n", -1);
        boolean enCoro = false;

        for (String rawLine : rawLines) {
            String trimmed = rawLine.trim();
            if (trimmed.isEmpty()) {
                resultado.add(new Linea(TipoLinea.VACIA, "", Collections.emptyList(), enCoro));
                continue;
            }

            if (trimmed.startsWith("{") && trimmed.endsWith("}") && trimmed.indexOf('{', 1) == -1) {
                String inner = trimmed.substring(1, trimmed.length() - 1).trim();
                int colon = inner.indexOf(':');
                String name = (colon >= 0 ? inner.substring(0, colon) : inner).trim().toLowerCase(Locale.ROOT);
                String value = colon >= 0 ? inner.substring(colon + 1).trim() : "";

                switch (name) {
                    case "soc":
                    case "start_of_chorus":
                        enCoro = true;
                        resultado.add(new Linea(TipoLinea.DIRECTIVA, value.isEmpty() ? "CORO" : value, Collections.emptyList(), true));
                        break;
                    case "eoc":
                    case "end_of_chorus":
                        enCoro = false;
                        break;
                    case "sov":
                    case "start_of_verse":
                        if (!value.isEmpty()) {
                            resultado.add(new Linea(TipoLinea.DIRECTIVA, value, Collections.emptyList(), enCoro));
                        }
                        break;
                    case "sob":
                    case "start_of_bridge":
                        resultado.add(new Linea(TipoLinea.DIRECTIVA, value.isEmpty() ? "PUENTE" : value, Collections.emptyList(), enCoro));
                        break;
                    case "c":
                    case "comment":
                    case "ci":
                    case "comment_italic":
                    case "cb":
                    case "comment_box":
                        if (!value.isEmpty()) {
                            resultado.add(new Linea(TipoLinea.DIRECTIVA, value, Collections.emptyList(), enCoro));
                        }
                        break;
                    case "capo":
                        if (!value.isEmpty()) {
                            resultado.add(new Linea(TipoLinea.DIRECTIVA, "Capo " + value, Collections.emptyList(), enCoro));
                        }
                        break;
                    default:
                        // eov, eob, title, artist, key, etc. se omiten del cuerpo
                        break;
                }
                continue;
            }

            List<Segmento> segmentos = parsearSegmentos(rawLine);
            resultado.add(new Linea(TipoLinea.LETRA, "", segmentos, enCoro));
        }

        return resultado;
    }

    @NonNull
    private static List<Segmento> parsearSegmentos(@NonNull String line) {
        List<Segmento> segmentos = new ArrayList<>();
        Matcher m = PATTERN_BRACKET.matcher(line);
        int cursor = 0;
        String pendingChord = "";
        StringBuilder pendingText = new StringBuilder();

        while (m.find()) {
            String inner = m.group(1);
            if (inner == null || !esAcordeValido(inner)) {
                pendingText.append(line, cursor, m.end());
                cursor = m.end();
                continue;
            }

            pendingText.append(line, cursor, m.start());
            if (!pendingChord.isEmpty() || pendingText.length() > 0) {
                segmentos.add(new Segmento(pendingChord, pendingText.toString()));
                pendingText.setLength(0);
            }
            pendingChord = inner.trim();
            cursor = m.end();
        }

        if (cursor < line.length()) {
            pendingText.append(line, cursor, line.length());
        }
        if (!pendingChord.isEmpty() || pendingText.length() > 0) {
            segmentos.add(new Segmento(pendingChord, pendingText.toString()));
        }
        return segmentos;
    }

    /**
     * Genera pares de líneas alineadas (acordes arriba, letra abajo) para fuentes monoespaciadas (PDF),
     * ajustando a {@code maxCols} caracteres para no desbordar ni partir acordes.
     */
    @NonNull
    public static List<ParDosLineas> renderizarDosLineas(@NonNull Linea linea, int maxCols) {
        List<ParDosLineas> pares = new ArrayList<>();
        if (linea.tipo != TipoLinea.LETRA) return pares;

        int limit = Math.max(20, maxCols);
        StringBuilder chordLine = new StringBuilder();
        StringBuilder textLine = new StringBuilder();

        for (Segmento seg : linea.segmentos) {
            String chord = seg.acorde;
            String text = seg.texto;

            int minSpan = chord.isEmpty() ? text.length() : Math.max(chord.length() + 1, text.length());
            if (textLine.length() > 0 && Math.max(chordLine.length(), textLine.length()) + minSpan > limit) {
                pares.add(new ParDosLineas(trimEnd(chordLine), trimEnd(textLine)));
                chordLine.setLength(0);
                textLine.setLength(0);
            }

            int col = Math.max(chordLine.length(), textLine.length());
            if (!chord.isEmpty()) {
                padTo(chordLine, col);
                padTo(textLine, col);
                chordLine.append(chord);
                // Garantizar al menos 1 espacio tras el acorde para que no se pegue al siguiente
                chordLine.append(' ');
            } else {
                padTo(chordLine, textLine.length());
            }

            if (text.length() <= limit) {
                textLine.append(text);
                padTo(chordLine, textLine.length());
            } else {
                // Trocear texto muy largo sin acordes por espacios
                int start = 0;
                while (start < text.length()) {
                    int remaining = limit - textLine.length();
                    if (remaining <= 0) {
                        pares.add(new ParDosLineas(trimEnd(chordLine), trimEnd(textLine)));
                        chordLine.setLength(0);
                        textLine.setLength(0);
                        remaining = limit;
                    }
                    int end = Math.min(text.length(), start + remaining);
                    if (end < text.length()) {
                        int lastSpace = text.lastIndexOf(' ', end);
                        if (lastSpace > start) {
                            end = lastSpace + 1;
                        }
                    }
                    textLine.append(text, start, end);
                    padTo(chordLine, textLine.length());
                    start = end;
                }
            }
        }

        if (chordLine.length() > 0 || textLine.length() > 0) {
            pares.add(new ParDosLineas(trimEnd(chordLine), trimEnd(textLine)));
        }
        return pares;
    }

    private static void padTo(StringBuilder sb, int targetLen) {
        while (sb.length() < targetLen) {
            sb.append(' ');
        }
    }

    private static String trimEnd(CharSequence cs) {
        int end = cs.length();
        while (end > 0 && cs.charAt(end - 1) == ' ') {
            end--;
        }
        return cs.subSequence(0, end).toString();
    }

    /**
     * Convierte un canto del formato clásico de comillas ({@code 'DO'}) a ChordPro ({@code [DO]}).
     * Cuando detecta una línea exclusiva de acordes seguida de una línea de letra, inserta cada
     * acorde en su columna visual correspondiente; en el resto reemplaza {@code 'DO'} por {@code [DO]}.
     */
    @NonNull
    public static String convertirAChordPro(@Nullable String texto) {
        if (texto == null || texto.isEmpty()) return "";
        if (esChordPro(texto) && texto.indexOf('\'') < 0) {
            return texto;
        }

        String[] lines = texto.split("\\r?\\n", -1);
        List<String> out = new ArrayList<>(lines.length);

        for (int i = 0; i < lines.length; i++) {
            String current = lines[i];
            List<AcordePosicion> acordes = extraerLineaSoloAcordes(current);
            if (acordes != null && !acordes.isEmpty() && i + 1 < lines.length) {
                String next = lines[i + 1];
                if (!next.trim().isEmpty()
                        && extraerLineaSoloAcordes(next) == null
                        && !PATTERN_LINE_DIRECTIVE_LABEL.matcher(next).matches()) {
                    out.add(fusionarAcordesEnLetra(acordes, reemplazarComillasEnLinea(next)));
                    i++;
                    continue;
                }
            }
            out.add(reemplazarComillasEnLinea(current));
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(out.get(i));
        }
        return sb.toString();
    }

    private static final class AcordePosicion {
        final int columna;
        final String acorde;

        AcordePosicion(int columna, String acorde) {
            this.columna = columna;
            this.acorde = acorde;
        }
    }

    @Nullable
    private static List<AcordePosicion> extraerLineaSoloAcordes(@NonNull String line) {
        if (line.indexOf('\'') < 0) return null;
        Matcher m = PATTERN_QUOTE.matcher(line);
        List<AcordePosicion> list = new ArrayList<>();
        StringBuilder resto = new StringBuilder();
        int lastEnd = 0;
        int removedQuotes = 0;

        while (m.find()) {
            String inner = m.group(1);
            if (inner != null && esAcordeValido(inner)) {
                resto.append(line, lastEnd, m.start());
                int visualCol = Math.max(0, m.start() - removedQuotes);
                list.add(new AcordePosicion(visualCol, inner.trim()));
                removedQuotes += 2;
                lastEnd = m.end();
            }
        }
        if (list.isEmpty()) return null;
        resto.append(line, lastEnd, line.length());

        String cleaned = resto.toString().replaceAll("[\\s|○\\-/.,]+", "");
        return cleaned.isEmpty() ? list : null;
    }

    @NonNull
    private static String fusionarAcordesEnLetra(@NonNull List<AcordePosicion> acordes, @NonNull String lyric) {
        StringBuilder sb = new StringBuilder(lyric);
        for (int i = acordes.size() - 1; i >= 0; i--) {
            AcordePosicion ap = acordes.get(i);
            int pos = ap.columna;
            if (pos > sb.length()) {
                // Solo rellenar al final si todos los acordes posteriores ya fueron insertados
                while (sb.length() < pos) {
                    sb.append(' ');
                }
            }
            sb.insert(pos, "[" + ap.acorde + "]");
        }
        return sb.toString();
    }

    @NonNull
    private static String reemplazarComillasEnLinea(@NonNull String line) {
        if (line.indexOf('\'') < 0) return line;
        Matcher m = PATTERN_QUOTE.matcher(line);
        StringBuffer sb = new StringBuffer(line.length());
        while (m.find()) {
            String inner = m.group(1);
            if (inner != null && esAcordeValido(inner)) {
                m.appendReplacement(sb, Matcher.quoteReplacement("[" + inner.trim() + "]"));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
