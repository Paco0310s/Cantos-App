package com.pacosotelo.coro.tools;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.pacosotelo.coro.BuildConfig;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Grupo;
import com.pacosotelo.coro.ui.LoginActivity;
import com.pacosotelo.coro.viewmodel.GruposViewModel;

import java.util.List;

public class MenuHelper {

    public static void cerrarSesion(Activity activity) {
        if (activity == null) return;
        GrupoActivoManager.desuscribirTodosLosGrupos(activity);
        FirebaseAuth.getInstance().signOut();
        try {
            GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                    .requestEmail()
                    .build();
            GoogleSignIn.getClient(activity, gso).signOut();
        } catch (Exception ignored) {
        }
        GrupoActivoManager.clear(activity);
        Intent intent = new Intent(activity, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        Transiciones.fade(activity);
        activity.finish();
    }

    public static void alertaAcercaDe(Activity activity) {
        if (activity == null) return;
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity, R.style.CustomMaterialDialog);
        builder.setTitle(activity.getString(R.string.acerca_de));
        
        // Configuramos la vista personalizada para incluir los links
        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_acerca_de, null);
        builder.setView(dialogView);
        
        TextView tvAppInfo = dialogView.findViewById(R.id.tvAppInfo);
        TextView tvUserInfo = dialogView.findViewById(R.id.tvUserInfo);
        TextView tvWeb = dialogView.findViewById(R.id.tvWeb);
        Button bDonar = dialogView.findViewById(R.id.bDonar);

        if (tvAppInfo != null) {
            tvAppInfo.setText(activity.getString(R.string.formato_info_app, BuildConfig.VERSION_NAME));
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        String email = currentUser != null && currentUser.getEmail() != null ? currentUser.getEmail() : "Invitado (sin cuenta)";
        String grupoCached = GrupoActivoManager.getCached(activity);
        String grupoActual = (currentUser == null)
                ? "Modo público"
                : (grupoCached.isEmpty() ? "Ninguno" : resolverNombreGrupo(activity, grupoCached));

        tvUserInfo.setText(activity.getString(R.string.formato_info_usuario, email, grupoActual));

        tvWeb.setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://pacosotelo.com")));
            } catch (Exception e) {
                // Ignore
            }
        });

        if (bDonar != null) {
            bDonar.setOnClickListener(v -> {
                try {
                    activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://pacosotelo.com/#donaciones")));
                } catch (Exception e) {
                    Toast.makeText(activity, "Error al abrir la página web", Toast.LENGTH_SHORT).show();
                }
            });
        }

        builder.setPositiveButton(R.string.aceptar, (dialog, which) -> dialog.dismiss());
        builder.show();
    }

    private static String resolverNombreGrupo(Activity activity, String grupoId) {
        if (activity instanceof FragmentActivity) {
            try {
                GruposViewModel vm = new ViewModelProvider((FragmentActivity) activity).get(GruposViewModel.class);
                List<Grupo> grupos = vm.getGrupos().getValue();
                if (grupos != null) {
                    for (Grupo g : grupos) {
                        if (g != null && grupoId.equals(g.getUuid())
                                && g.getNombre() != null && !g.getNombre().trim().isEmpty()) {
                            return g.getNombre().trim();
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return grupoId;
    }

    public static void toggleTheme(Context context) {
        if (context == null) return;
        SharedPreferences pref = context.getSharedPreferences("theme_pref", Context.MODE_PRIVATE);
        boolean isDark = pref.getBoolean("is_dark_mode", false);
        boolean newMode = !isDark;
        pref.edit().putBoolean("is_dark_mode", newMode).apply();
        AppCompatDelegate.setDefaultNightMode(newMode ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
    }

    public static void crearGrupoRepertorioRapido(Activity activity, GruposViewModel gruposViewModel) {
        if (activity == null || gruposViewModel == null) return;
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(activity, "Inicia sesión primero", Toast.LENGTH_SHORT).show();
            return;
        }
        GrupoActivoManager.resolveUsuarioActivo(activity, usuarioFinal -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (usuarioFinal == null) {
                Toast.makeText(activity, "Inicia sesión primero", Toast.LENGTH_SHORT).show();
                return;
            }
            gruposViewModel.crearNuevoGrupo(usuarioFinal, activity.getString(R.string.nombre_grupo_personal));
        });
    }

    public static void mostrarDialogoRequiereGrupo(Activity activity, GruposViewModel gruposViewModel, Runnable onCancel) {
        if (activity == null || gruposViewModel == null) return;

        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(activity, "Inicia sesión primero", Toast.LENGTH_SHORT).show();
            if (onCancel != null) onCancel.run();
            return;
        }

        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_requiere_grupo, null);
        MaterialButton btnRapido = dialogView.findViewById(R.id.btnCrearRepertorioRapido);
        MaterialButton btnCrearOtro = dialogView.findViewById(R.id.btnCrearOtroGrupo);
        MaterialButton btnUnirse = dialogView.findViewById(R.id.btnUnirseOtroGrupo);

        final boolean[] actionChosen = {false};

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity, R.style.CustomMaterialDialog)
                .setTitle(R.string.titulo_requiere_grupo)
                .setView(dialogView)
                .setNegativeButton(R.string.cancelar, (d, which) -> {
                    if (!actionChosen[0] && onCancel != null) {
                        onCancel.run();
                    }
                    d.dismiss();
                })
                .create();

        dialog.setOnCancelListener(d -> {
            if (!actionChosen[0] && onCancel != null) {
                onCancel.run();
            }
        });

        btnRapido.setOnClickListener(v -> {
            actionChosen[0] = true;
            dialog.dismiss();
            crearGrupoRepertorioRapido(activity, gruposViewModel);
        });

        btnCrearOtro.setOnClickListener(v -> {
            actionChosen[0] = true;
            dialog.dismiss();
            mostrarDialogoCrearGrupo(activity, gruposViewModel);
        });

        btnUnirse.setOnClickListener(v -> {
            actionChosen[0] = true;
            dialog.dismiss();
            mostrarDialogoUnirseGrupo(activity, gruposViewModel);
        });

        dialog.show();
    }

    public static void mostrarDialogoCrearGrupo(Activity activity, GruposViewModel gruposViewModel) {
        if (activity == null || gruposViewModel == null) return;

        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(activity, "Inicia sesión primero", Toast.LENGTH_SHORT).show();
            return;
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity, R.style.CustomMaterialDialog);
        builder.setTitle(activity.getString(R.string.titulo_crear_grupo));

        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_input_field, null);
        TextInputLayout inputLayout = dialogView.findViewById(R.id.dialogInputLayout);
        TextInputEditText inputEditText = dialogView.findViewById(R.id.dialogInputEditText);
        inputLayout.setHint(activity.getString(R.string.titulo_crear_grupo));

        builder.setView(dialogView);
        builder.setCancelable(true);
        builder.setNegativeButton(activity.getString(R.string.cancelar), (dialog, which) -> dialog.dismiss());
        builder.setPositiveButton(activity.getString(R.string.btn_crear), (dialog, which) -> {
            String nombreGrupo = inputEditText.getText() != null ? inputEditText.getText().toString().trim() : "";
            if (!nombreGrupo.isEmpty()) {
                GrupoActivoManager.resolveUsuarioActivo(activity, usuarioFinal -> {
                    if (activity.isFinishing() || activity.isDestroyed() || usuarioFinal == null) return;
                    gruposViewModel.crearNuevoGrupo(usuarioFinal, nombreGrupo);
                });
            } else {
                Toast.makeText(activity, activity.getString(R.string.msg_ingresa_nombre_grupo), Toast.LENGTH_SHORT).show();
            }
        });

        builder.show();
    }

    public static void mostrarDialogoUnirseGrupo(Activity activity, GruposViewModel gruposViewModel) {
        if (activity == null || gruposViewModel == null) return;

        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(activity, "Inicia sesión primero", Toast.LENGTH_SHORT).show();
            return;
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity, R.style.CustomMaterialDialog);
        builder.setTitle(activity.getString(R.string.titulo_unirse_grupo));

        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_input_field, null);
        TextInputLayout inputLayout = dialogView.findViewById(R.id.dialogInputLayout);
        TextInputEditText inputEditText = dialogView.findViewById(R.id.dialogInputEditText);
        inputLayout.setHint(activity.getString(R.string.msg_ingresa_codigo_grupo));
        inputEditText.setAllCaps(true);

        builder.setView(dialogView);
        builder.setCancelable(true);
        builder.setNegativeButton(activity.getString(R.string.cancelar), (dialog, which) -> dialog.dismiss());
        builder.setPositiveButton(activity.getString(R.string.btn_unirse), (dialog, which) -> {
            String codigo = inputEditText.getText() != null ? inputEditText.getText().toString().trim().toUpperCase() : "";
            if (codigo.length() == 6) {
                GrupoActivoManager.resolveUsuarioActivo(activity, usuarioFinal -> {
                    if (activity.isFinishing() || activity.isDestroyed() || usuarioFinal == null) return;
                    gruposViewModel.unirseAGrupo(usuarioFinal, codigo);
                });
            } else {
                Toast.makeText(activity, activity.getString(R.string.msg_codigo_invalido), Toast.LENGTH_SHORT).show();
            }
        });

        builder.show();
    }
}
