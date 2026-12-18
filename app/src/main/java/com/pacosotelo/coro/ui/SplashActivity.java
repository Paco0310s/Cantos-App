package com.pacosotelo.coro.ui;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.pacosotelo.coro.BuildConfig;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.databinding.ActivitySplashBinding;
import com.pacosotelo.coro.repository.AppConfigRepository;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.NetworkHelper;
import com.pacosotelo.coro.tools.Transiciones;

import androidx.lifecycle.ViewModelProvider;
import com.pacosotelo.coro.viewmodel.AuthViewModel;

//Clase que hace un splash mientras se obtiene el usuario
@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {
    private ActivitySplashBinding binding;
    private AuthViewModel authViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableAuto(this);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        EdgeToEdgeHelper.applyRootInsets(this, false);
        binding.tvVersionSplash.setText("v" + BuildConfig.VERSION_NAME);

        // Firebase Analytics y Crashlytics para poder observar informacion de la app posteriormente
        FirebaseAnalytics.getInstance(this);

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        authViewModel.getUserAuthenticated().observe(this, usuario -> {
            if (usuario != null) {
                Intent i = new Intent(SplashActivity.this, MenuLateralActivity.class);
                i.putExtra("usuario", usuario);
                startActivity(i);
                Transiciones.fade(this);
                finish();
            }
        });

        authViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                authViewModel.clearErrorMessage();
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
                if (authViewModel.getCurrentFirebaseUser() == null) {
                    abrirLogin();
                } else {
                    mostrarErrorConexion("No se pudo iniciar sesión en este momento.\n\nVerifica tu conexión e inténtalo nuevamente.");
                }
            }
        });

        verificarConfiguracion();
    }

    private void verificarConfiguracion() {
        if (isFinishing() || isDestroyed()) return;

        if (!NetworkHelper.isNetworkAvailable(this) && authViewModel.getCurrentFirebaseUser() != null) {
            // Sin conexión pero con sesión activa: permitir entrar con datos en caché offline
            redireccionar();
            return;
        }

        authViewModel.loadAppConfig(new AppConfigRepository.ConfigCallback() {
            @Override
            public void onLoaded(@NonNull AppConfigRepository.AppConfig config) {
                if (isFinishing() || isDestroyed()) return;
                if (!config.hasMantenimiento) {
                    if (authViewModel.getCurrentFirebaseUser() != null) {
                        redireccionar();
                    } else {
                        mostrarErrorConexion("Ocurrió un error al contactar con el servidor.\n\nPor favor, verifica tu conexión a internet e intenta abrir la aplicación de nuevo.");
                    }
                    return;
                }
                if (config.mantenimiento) {
                    mostrarMensajeMantenimiento();
                    return;
                }
                if (!config.hasVersion) {
                    if (authViewModel.getCurrentFirebaseUser() != null) {
                        redireccionar();
                    } else {
                        mostrarErrorConexion("No se pudo verificar la versión de la aplicación.\n\nPor favor, asegúrate de estar conectado a internet e inténtalo nuevamente.");
                    }
                    return;
                }
                if (BuildConfig.VERSION_CODE >= config.versionMinima) {
                    redireccionar();
                } else {
                    mostrarMensajeActualizacion();
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                if (authViewModel.getCurrentFirebaseUser() != null) {
                    redireccionar();
                } else {
                    mostrarErrorConexion("Ocurrió un error al contactar con el servidor.\n\nPor favor, verifica tu conexión a internet e intenta abrir la aplicación de nuevo.");
                }
            }
        });
    }

    private void mostrarMensajeMantenimiento() {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog);
        builder.setTitle("Modo Mantenimiento");
        String mensaje = "Los servidores de la aplicación se encuentran en mantenimiento para traerte nuevas mejoras.\n\nPor favor, intenta ingresar nuevamente más tarde.";
        builder.setMessage(mensaje);
        builder.setCancelable(false);
        builder.setPositiveButton("Entendido", (dialog, which) -> finishAffinity());
        builder.show();
    }

    private void mostrarMensajeActualizacion() {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog);
        builder.setTitle("Actualización Disponible");
        String mensaje = "Hay una nueva versión de la aplicación disponible. Por favor actualiza para disfrutar de las nuevas funciones.";
        builder.setMessage(mensaje);
        builder.setCancelable(false);
        builder.setPositiveButton("Actualizar", (dialog, which) -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.pacosotelo.coro")));
            } catch (ActivityNotFoundException anfe) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.pacosotelo.coro")));
                } catch (ActivityNotFoundException ignored) {
                    Toast.makeText(this, "No se pudo abrir Google Play", Toast.LENGTH_SHORT).show();
                }
            }
            finishAffinity();
        });
        builder.setNegativeButton(R.string.cancelar, (dialog, which) -> finishAffinity());
        builder.show();
    }

    private void mostrarErrorConexion(String mensaje) {
        if (isFinishing() || isDestroyed()) return;
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog);
        builder.setTitle("Error de conexión");
        builder.setMessage(mensaje);
        builder.setCancelable(false);
        builder.setPositiveButton("Reintentar", (dialog, which) -> verificarConfiguracion());
        builder.setNeutralButton("Modo sin cuenta", (dialog, which) -> {
            Intent i = new Intent(SplashActivity.this, MenuLateralActivity.class);
            i.putExtra("guest", true);
            startActivity(i);
            Transiciones.fade(this);
            finish();
        });
        builder.setNegativeButton("Salir", (dialog, which) -> finishAffinity());
        builder.show();
    }

    private void abrirLogin() {
        Intent i = new Intent(SplashActivity.this, LoginActivity.class);
        startActivity(i);
        Transiciones.fade(this);
        finish();
    }

    private void redireccionar() {
        if (isFinishing() || isDestroyed()) return;
        // Si el usuario ya ha iniciado sesión previamente
        if (authViewModel.getCurrentFirebaseUser() != null) {
            authViewModel.handleExistingUser(true);
        } else { // Si no ha iniciado sesión hacemos un intent al login
            abrirLogin();
        }
    }
}