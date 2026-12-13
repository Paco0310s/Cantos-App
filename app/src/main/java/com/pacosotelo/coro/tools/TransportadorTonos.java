package com.pacosotelo.coro.tools;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pacosotelo.coro.R;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class TransportadorTonos {

    private static final Map<String, String> TONOS_ARRIBA;
    private static final Map<String, String> TONOS_ABAJO;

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
    }

    private TransportadorTonos() {
    }

    public interface Callback {
        String getTonoActual();

        void onBajarMedioTono();

        void onSubirMedioTono();

        void onAbrirAvanzado();
    }

    public static String transponerTexto(String texto, boolean subir) {
        if (texto == null) return "";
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

    public static String transponerTonoSimple(String tonoActual, boolean subir) {
        if (tonoActual == null) return null;
        String trimmed = tonoActual.trim();
        Map<String, String> mapa = subir ? TONOS_ARRIBA : TONOS_ABAJO;
        String nuevo = mapa.get(trimmed);
        return nuevo != null ? nuevo : tonoActual;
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
