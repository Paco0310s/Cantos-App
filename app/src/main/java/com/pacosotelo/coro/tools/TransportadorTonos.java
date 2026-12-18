package com.pacosotelo.coro.tools;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pacosotelo.coro.R;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fuente única para transporte de tonos, comillas de acordes y resaltado de sintaxis.
 */
public final class TransportadorTonos {

    public static final String[] ESCALA = {
            "DO", "DO#", "RE", "MIb", "MI", "FA", "FA#", "SOL", "SOL#", "LA", "SIb", "SI"
    };

    private static final String[] NOTAS_VALIDAS = {"DO", "RE", "MI", "FA", "SOL", "LA", "SI"};

    public static final Pattern PATTERN_CHORD = Pattern.compile("'([^']+)'");
    public static final Pattern PATTERN_DIRECTIVE = Pattern.compile(
            "\\b(INTRO|CORO|ESTROFA|PUENTE|OUTRO|FINAL|SOLO|INTERLUDIO|VIOLIN|VIOLÍN|GUITARRA|MANDOLINA|FLAUTA|PIANO|TROMPETA|TONO|TONOS|BIS|\\d+\\s*VECES|\\d+X)\\b|[\\[\\(][^\\]\\)]+[\\]\\)]"
    );

    private static final Map<String, String> TONOS_ARRIBA;
    private static final Map<String, String> TONOS_ABAJO;
    private static final Map<String, String> ENARMONICOS;

    static {
        Map<String, String> arriba = new HashMap<>();
        Map<String, String> abajo = new HashMap<>();

        for (String extra : Constantes.extras) {
            arriba.put("DO" + extra, "DO#" + extra);
            arriba.put("DO#" + extra, "RE" + extra);
            arriba.put("REb" + extra, "RE" + extra);
            arriba.put("RE" + extra, "MIb" + extra);
            arriba.put("RE#" + extra, "MI" + extra);
            arriba.put("MIb" + extra, "MI" + extra);
            arriba.put("MI" + extra, "FA" + extra);
            arriba.put("FA" + extra, "FA#" + extra);
            arriba.put("FA#" + extra, "SOL" + extra);
            arriba.put("SOLb" + extra, "SOL" + extra);
            arriba.put("SOL" + extra, "SOL#" + extra);
            arriba.put("SOL#" + extra, "LA" + extra);
            arriba.put("LAb" + extra, "LA" + extra);
            arriba.put("LA" + extra, "SIb" + extra);
            arriba.put("LA#" + extra, "SI" + extra);
            arriba.put("SIb" + extra, "SI" + extra);
            arriba.put("SI" + extra, "DO" + extra);

            abajo.put("DO" + extra, "SI" + extra);
            abajo.put("DO#" + extra, "DO" + extra);
            abajo.put("REb" + extra, "DO" + extra);
            abajo.put("RE" + extra, "DO#" + extra);
            abajo.put("RE#" + extra, "RE" + extra);
            abajo.put("MIb" + extra, "RE" + extra);
            abajo.put("MI" + extra, "MIb" + extra);
            abajo.put("FA" + extra, "MI" + extra);
            abajo.put("FA#" + extra, "FA" + extra);
            abajo.put("SOLb" + extra, "FA" + extra);
            abajo.put("SOL" + extra, "FA#" + extra);
            abajo.put("SOL#" + extra, "SOL" + extra);
            abajo.put("LAb" + extra, "SOL" + extra);
            abajo.put("LA" + extra, "SOL#" + extra);
            abajo.put("LA#" + extra, "LA" + extra);
            abajo.put("SIb" + extra, "LA" + extra);
            abajo.put("SI" + extra, "SIb" + extra);
        }

        TONOS_ARRIBA = Collections.unmodifiableMap(arriba);
        TONOS_ABAJO = Collections.unmodifiableMap(abajo);

        Map<String, String> enarm = new HashMap<>();
        enarm.put("REb", "DO#");
        enarm.put("RE#", "MIb");
        enarm.put("SOLb", "FA#");
        enarm.put("LAb", "SOL#");
        enarm.put("LA#", "SIb");
        ENARMONICOS = Collections.unmodifiableMap(enarm);
    }

    private TransportadorTonos() {
    }

    public interface Callback {
        String getTonoActual();

        void onBajarMedioTono();

        void onSubirMedioTono();

        void onAbrirAvanzado();
    }

    public interface AvanzadoCallback {
        void onTransportar(@NonNull String tonoOrigen, @NonNull String tonoDestino, @NonNull String nuevoTonoConSufijo);
    }

    @NonNull
    public static String transponerTexto(@Nullable String texto, boolean subir) {
        if (texto == null) return "";
        if (ChordProHelper.esChordPro(texto)) {
            return ChordProHelper.transponerTexto(texto, subir ? 1 : -1);
        }
        Map<String, String> mapa = subir ? TONOS_ARRIBA : TONOS_ABAJO;
        String[] palabras = texto.split("'", -1);
        StringBuilder nuevaLetra = new StringBuilder();

        for (String palabra : palabras) {
            String reemplazado = mapa.get(palabra);
            if (reemplazado != null) {
                nuevaLetra.append("'").append(reemplazado).append("'");
            } else {
                nuevaLetra.append(palabra);
            }
        }
        return nuevaLetra.toString();
    }

    @NonNull
    public static String transponerEntreTonos(@Nullable String texto, @Nullable String original, @Nullable String destino) {
        if (texto == null) return "";
        int idxOriginal = indiceEnEscala(extraerBaseTono(original));
        int idxDestino = indiceEnEscala(extraerBaseTono(destino));
        if (idxOriginal == -1 || idxDestino == -1) {
            return texto;
        }
        int diferencia = (idxDestino - idxOriginal + 12) % 12;
        if (diferencia == 0) {
            return texto;
        }
        if (ChordProHelper.esChordPro(texto)) {
            return ChordProHelper.transponerTexto(texto, diferencia);
        }
        String resultado = texto;
        for (int i = 0; i < diferencia; i++) {
            resultado = transponerTexto(resultado, true);
        }
        return resultado;
    }

    @Nullable
    public static String transponerTonoSimple(@Nullable String tonoActual, boolean subir) {
        if (tonoActual == null) return null;
        String trimmed = tonoActual.trim();
        Map<String, String> mapa = subir ? TONOS_ARRIBA : TONOS_ABAJO;
        String nuevo = mapa.get(trimmed);
        if (nuevo != null) {
            return nuevo;
        }
        if (ChordProHelper.esAcordeValido(trimmed)) {
            return ChordProHelper.transponerAcorde(trimmed, subir ? 1 : -1);
        }
        return tonoActual;
    }

    @NonNull
    public static String extraerBaseTono(@Nullable String tono) {
        if (tono == null) return "";
        String trimmed = tono.trim();
        String raiz = ChordProHelper.extraerRaiz(trimmed);
        if (!raiz.isEmpty()) {
            return raiz;
        }
        return trimmed.replaceAll("(m7|M7|7|m|M)$", "");
    }

    @NonNull
    public static String extraerSufijoTono(@Nullable String tono) {
        if (tono == null) return "";
        String trimmed = tono.trim();
        String base = extraerBaseTono(trimmed);
        return trimmed.substring(base.length());
    }

    @Nullable
    public static String obtenerPrimerAcorde(@Nullable String letra) {
        if (letra == null || letra.isEmpty()) return null;
        if (ChordProHelper.esChordPro(letra)) {
            return ChordProHelper.obtenerPrimerAcorde(letra);
        }
        Matcher matcher = PATTERN_CHORD.matcher(letra);
        while (matcher.find()) {
            String acorde = matcher.group(1);
            if (acorde != null) {
                String base = acorde.replaceAll("[mM7b#]", "");
                for (String v : NOTAS_VALIDAS) {
                    if (base.startsWith(v)) {
                        return acorde;
                    }
                }
            }
        }
        return null;
    }

    @NonNull
    public static String quitarTonos(@Nullable String letra) {
        if (letra == null) return "";
        if (ChordProHelper.esChordPro(letra)) {
            return ChordProHelper.quitarAcordes(letra);
        }
        String[] palabras = letra.split("'", -1);
        StringBuilder nuevaLetra = new StringBuilder();
        for (String palabra : palabras) {
            if (!TONOS_ARRIBA.containsKey(palabra)) {
                nuevaLetra.append(palabra);
            }
        }
        return nuevaLetra.toString()
                .replace("○", " ")
                .replace("|", " ")
                .replace("---", "   ")
                .replaceAll("(?m)^[ \t]*\r?\n", "");
    }

    @NonNull
    public static String alternarComillas(@Nullable String letra) {
        if (letra == null) return "";
        if (letra.contains("'")) {
            return letra.replace("'", "");
        }
        String resultado = letra;
        for (String tono : Constantes.tonos) {
            for (int i = Constantes.extras.length - 1; i >= 0; i--) {
                String nuevoTono = tono + Constantes.extras[i];
                resultado = resultado.replace(nuevoTono, "'" + nuevoTono + "'");
            }
        }
        resultado = resultado.replace("'''", "'");
        resultado = resultado.replace("''", "'");

        for (int i = 1; i < Constantes.extras.length; i++) {
            String nuevoExtra = "'" + Constantes.extras[i];
            resultado = resultado.replace(nuevoExtra, Constantes.extras[i]);
        }

        resultado = resultado.replace("'#", "#");
        resultado = resultado.replace("'b", "b");
        return resultado;
    }

    public static void resaltarSintaxis(@NonNull Context context, @Nullable Editable s) {
        if (s == null) return;

        for (ForegroundColorSpan span : s.getSpans(0, s.length(), ForegroundColorSpan.class)) {
            s.removeSpan(span);
        }
        for (StyleSpan span : s.getSpans(0, s.length(), StyleSpan.class)) {
            s.removeSpan(span);
        }

        String texto = s.toString();
        boolean esChordPro = ChordProHelper.esChordPro(texto);
        int chordColor = ContextCompat.getColor(context, R.color.chord_highlight_color);
        int directiveColor = ContextCompat.getColor(context, R.color.directive_highlight_color);

        Matcher matcherDirective = PATTERN_DIRECTIVE.matcher(texto);
        while (matcherDirective.find()) {
            String grp = matcherDirective.group();
            if (grp.startsWith("[") && grp.endsWith("]")
                    && ChordProHelper.esAcordeValido(grp.substring(1, grp.length() - 1))) {
                continue;
            }
            s.setSpan(new ForegroundColorSpan(directiveColor), matcherDirective.start(), matcherDirective.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new StyleSpan(Typeface.BOLD_ITALIC), matcherDirective.start(), matcherDirective.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        Matcher matcherCurly = ChordProHelper.PATTERN_CURLY_DIRECTIVE.matcher(texto);
        while (matcherCurly.find()) {
            s.setSpan(new ForegroundColorSpan(directiveColor), matcherCurly.start(), matcherCurly.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new StyleSpan(Typeface.BOLD_ITALIC), matcherCurly.start(), matcherCurly.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        if (esChordPro) {
            Matcher matcherBracket = ChordProHelper.PATTERN_BRACKET.matcher(texto);
            while (matcherBracket.find()) {
                if (ChordProHelper.esAcordeValido(matcherBracket.group(1))) {
                    s.setSpan(new ForegroundColorSpan(chordColor), matcherBracket.start(), matcherBracket.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    s.setSpan(new StyleSpan(Typeface.BOLD), matcherBracket.start(), matcherBracket.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }

        Matcher matcherChord = PATTERN_CHORD.matcher(texto);
        while (matcherChord.find()) {
            s.setSpan(new ForegroundColorSpan(chordColor), matcherChord.start(), matcherChord.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new StyleSpan(Typeface.BOLD), matcherChord.start(), matcherChord.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    @NonNull
    public static SpannableString formatearLetraLectura(@NonNull Context context, @Nullable String letra) {
        if (letra == null) {
            return new SpannableString("");
        }

        String letraSinComillas = letra.replace("'", "");
        SpannableString spannable = new SpannableString(letraSinComillas);

        int chordColor = ContextCompat.getColor(context, R.color.chord_highlight_color);
        Matcher m = PATTERN_CHORD.matcher(letra);
        int offset = 0;

        while (m.find()) {
            int cleanStart = m.start() - offset;
            int cleanEnd = m.end() - offset - 2;
            offset += 2;

            if (cleanStart >= 0 && cleanEnd <= spannable.length() && cleanStart < cleanEnd) {
                spannable.setSpan(new ForegroundColorSpan(chordColor), cleanStart, cleanEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new StyleSpan(Typeface.BOLD), cleanStart, cleanEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        int directiveColor = ContextCompat.getColor(context, R.color.directive_highlight_color);
        Matcher mDirective = PATTERN_DIRECTIVE.matcher(letraSinComillas);
        while (mDirective.find()) {
            int start = mDirective.start();
            int end = mDirective.end();
            if (start >= 0 && end <= spannable.length()) {
                spannable.setSpan(new ForegroundColorSpan(directiveColor), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new StyleSpan(Typeface.BOLD_ITALIC), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        return spannable;
    }

    public static void mostrarDialogoRapido(Activity activity, Callback callback) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || callback == null) {
            return;
        }

        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_transportar_rapido, null);
        TextView tvEstado = dialogView.findViewById(R.id.tvEstadoTransporte);
        MaterialButton btnBajar = dialogView.findViewById(R.id.btnBajarMedioTono);
        MaterialButton btnSubir = dialogView.findViewById(R.id.btnSubirMedioTono);
        MaterialButton btnAvanzado = dialogView.findViewById(R.id.btnTransportarAvanzado);

        final int[] semitonos = {0};
        actualizarEstado(tvEstado, callback.getTonoActual(), semitonos[0]);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity, R.style.CustomMaterialDialog)
                .setTitle("Transportar tono")
                .setView(dialogView)
                .setPositiveButton(R.string.listo, (d, which) -> d.dismiss())
                .create();

        btnBajar.setOnClickListener(v -> {
            callback.onBajarMedioTono();
            semitonos[0]--;
            actualizarEstado(tvEstado, callback.getTonoActual(), semitonos[0]);
        });

        btnSubir.setOnClickListener(v -> {
            callback.onSubirMedioTono();
            semitonos[0]++;
            actualizarEstado(tvEstado, callback.getTonoActual(), semitonos[0]);
        });

        btnAvanzado.setOnClickListener(v -> {
            dialog.dismiss();
            callback.onAbrirAvanzado();
        });

        dialog.show();
    }

    public static void mostrarDialogoAvanzado(
            @Nullable Activity activity,
            @Nullable String tonoActual,
            @Nullable String letraActual,
            @NonNull AvanzadoCallback callback
    ) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity, R.style.CustomMaterialDialog);
        builder.setTitle("Transportar a otro tono");

        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_transportar, null);
        builder.setView(dialogView);

        TextView tvAviso = dialogView.findViewById(R.id.tvAvisoTono);
        Spinner spinnerOriginal = dialogView.findViewById(R.id.spinnerOriginal);
        Spinner spinnerDestino = dialogView.findViewById(R.id.spinnerDestino);

        String tonoOriginalBruto = "DO";
        if (tonoActual != null && !tonoActual.trim().isEmpty()) {
            tonoOriginalBruto = tonoActual.trim();
        } else {
            String primerAcorde = obtenerPrimerAcorde(letraActual);
            if (primerAcorde != null) {
                tonoOriginalBruto = primerAcorde;
                if (tvAviso != null) {
                    tvAviso.setVisibility(View.VISIBLE);
                    tvAviso.setText("Este canto no tiene tono registrado. Hemos detectado que empieza en '" + primerAcorde + "'. Confirma si es correcto.");
                }
            } else if (tvAviso != null) {
                tvAviso.setVisibility(View.VISIBLE);
                tvAviso.setText("Este canto no tiene tono registrado. Elige el tono base manualmente.");
            }
        }

        final String tonoDetectado = tonoOriginalBruto;
        final boolean usarAmericana = ChordProHelper.esNotacionAmericana(tonoDetectado);
        String[] escalaOpciones = usarAmericana ? ChordProHelper.getEscalaAmericana() : ESCALA;
        ArrayAdapter<String> adapterTonos = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, escalaOpciones);
        spinnerOriginal.setAdapter(adapterTonos);
        spinnerDestino.setAdapter(adapterTonos);

        String tonoBase = extraerBaseTono(tonoDetectado);
        final String sufijo = extraerSufijoTono(tonoDetectado);
        final int idxDetectado = indiceEnEscala(tonoBase);

        int checkedItem = Math.max(idxDetectado, 0);
        spinnerOriginal.setSelection(checkedItem);
        spinnerDestino.setSelection(checkedItem);

        builder.setPositiveButton("Transportar", (dialog, which) -> {
            String origen = (String) spinnerOriginal.getSelectedItem();
            String destino = (String) spinnerDestino.getSelectedItem();
            if (origen == null || destino == null) return;
            int idxOrigen = indiceEnEscala(origen);
            int idxDestino = indiceEnEscala(destino);
            String nuevoTono;
            if (idxOrigen >= 0 && idxDestino >= 0 && idxOrigen == idxDetectado
                    && ChordProHelper.esAcordeValido(tonoDetectado)) {
                int delta = (idxDestino - idxOrigen + 12) % 12;
                nuevoTono = delta == 0 ? tonoDetectado : ChordProHelper.transponerAcorde(tonoDetectado, delta);
            } else {
                nuevoTono = destino + sufijo;
            }
            callback.onTransportar(origen, destino, nuevoTono);
            dialog.dismiss();
            Toast.makeText(activity, "Tono transportado a " + nuevoTono, Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Cancelar", null);
        builder.show();
    }

    private static int indiceEnEscala(@Nullable String base) {
        if (base == null || base.isEmpty()) return -1;
        String normalizado = ENARMONICOS.getOrDefault(base, base);
        for (int i = 0; i < ESCALA.length; i++) {
            if (ESCALA[i].equals(normalizado)) {
                return i;
            }
        }
        return ChordProHelper.indiceNota(base);
    }

    private static void actualizarEstado(TextView tvEstado, String tonoActual, int semitonos) {
        if (tvEstado == null) return;
        String etiquetaSemitonos;
        if (semitonos == 0) {
            etiquetaSemitonos = "0 semitonos";
        } else {
            String signo = semitonos > 0 ? "+" : "";
            etiquetaSemitonos = signo + semitonos + (Math.abs(semitonos) == 1 ? " semitono" : " semitonos");
        }

        if (tonoActual != null && !tonoActual.trim().isEmpty()) {
            tvEstado.setText("Tono actual: " + tonoActual.trim() + "  •  " + etiquetaSemitonos);
        } else {
            tvEstado.setText(etiquetaSemitonos);
        }
    }
}
