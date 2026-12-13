package com.pacosotelo.coro.tools;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.pacosotelo.coro.R;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class NotificacionesHelper {

    public static final String ENDPOINT_ENVIAR = "https://api.cantos.pacosotelo.com/notificaciones/enviar";
    private static final ExecutorService HTTP_EXECUTOR = Executors.newSingleThreadExecutor();

    private NotificacionesHelper() {
    }

    public static void mostrarDialogoEnviar(
            Activity activity,
            String tipo,
            String grupoId,
            String descripcionDestino
    ) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(activity, activity.getString(R.string.msg_no_usuario), Toast.LENGTH_SHORT).show();
            return;
        }

        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_enviar_notificacion, null);
        TextView tvDestino = dialogView.findViewById(R.id.tvDestinoNotificacion);
        TextInputEditText etTitulo = dialogView.findViewById(R.id.etTituloNotificacion);
        TextInputEditText etMensaje = dialogView.findViewById(R.id.etMensajeNotificacion);

        if (tvDestino != null) {
            if (descripcionDestino != null && !descripcionDestino.trim().isEmpty()) {
                tvDestino.setVisibility(View.VISIBLE);
                tvDestino.setText(descripcionDestino);
            } else {
                tvDestino.setVisibility(View.GONE);
            }
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity, R.style.CustomMaterialDialog)
                .setTitle(R.string.titulo_enviar_notificacion)
                .setView(dialogView)
                .setPositiveButton(R.string.btn_enviar, null)
                .setNegativeButton(R.string.cancelar, (d, which) -> d.dismiss())
                .create();

        dialog.setOnShowListener(d -> {
            Button positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positiveBtn.setOnClickListener(v -> {
                String titulo = etTitulo.getText() != null ? etTitulo.getText().toString().trim() : "";
                String mensaje = etMensaje.getText() != null ? etMensaje.getText().toString().trim() : "";

                if (titulo.isEmpty()) {
                    etTitulo.setError(activity.getString(R.string.msg_requerido));
                    return;
                }
                if (mensaje.isEmpty()) {
                    etMensaje.setError(activity.getString(R.string.msg_requerido));
                    return;
                }

                positiveBtn.setEnabled(false);
                positiveBtn.setText("Enviando...");

                currentUser.getIdToken(false).addOnCompleteListener(tokenTask -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;

                    if (!tokenTask.isSuccessful() || tokenTask.getResult() == null || tokenTask.getResult().getToken() == null) {
                        positiveBtn.setEnabled(true);
                        positiveBtn.setText(R.string.btn_enviar);
                        Toast.makeText(activity, "No se pudo validar tu sesión. Intenta de nuevo.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    final String idToken = tokenTask.getResult().getToken();
                    HTTP_EXECUTOR.execute(() -> {
                        String errorMsg = enviarPorHttp(idToken, tipo, grupoId, titulo, mensaje);
                        activity.runOnUiThread(() -> {
                            if (activity.isFinishing() || activity.isDestroyed()) return;
                            if (errorMsg == null) {
                                Toast.makeText(activity, R.string.msg_notificacion_enviada, Toast.LENGTH_SHORT).show();
                                if (dialog.isShowing()) dialog.dismiss();
                            } else {
                                positiveBtn.setEnabled(true);
                                positiveBtn.setText(R.string.btn_enviar);
                                Toast.makeText(activity, errorMsg, Toast.LENGTH_LONG).show();
                            }
                        });
                    });
                });
            });
        });

        dialog.show();
    }

    private static String enviarPorHttp(
            String idToken,
            String tipo,
            String grupoId,
            String titulo,
            String mensaje
    ) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(ENDPOINT_ENVIAR);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Authorization", "Bearer " + idToken);

            JSONObject payload = new JSONObject();
            payload.put("tipo", tipo);
            if (grupoId != null && !grupoId.trim().isEmpty()) {
                payload.put("grupoId", grupoId.trim());
            }
            payload.put("titulo", titulo);
            payload.put("mensaje", mensaje);

            byte[] input = payload.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(input, 0, input.length);
            }

            int status = conn.getResponseCode();
            if (status >= 200 && status < 300) {
                return null;
            }

            String body = leerStream(conn.getErrorStream());
            if (!body.isEmpty()) {
                try {
                    JSONObject errJson = new JSONObject(body);
                    if (errJson.has("message")) {
                        return errJson.optString("message");
                    }
                } catch (Exception ignored) {
                }
            }
            return "Error al enviar notificación (código " + status + ")";
        } catch (Exception e) {
            return "No se pudo conectar con el servidor de notificaciones";
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String leerStream(InputStream stream) {
        if (stream == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        } catch (Exception ignored) {
        }
        return sb.toString();
    }
}
