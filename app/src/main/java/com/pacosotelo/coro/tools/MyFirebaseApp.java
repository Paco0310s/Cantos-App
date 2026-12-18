package com.pacosotelo.coro.tools;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.SharedPreferences;
import android.os.Build;
import androidx.appcompat.app.AppCompatDelegate;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.messaging.FirebaseMessaging;

public class MyFirebaseApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        FirebaseDatabase.getInstance().setPersistenceEnabled(true);
        FirebaseDatabase.getInstance().getReference("constantes").child("mantenimiento").keepSynced(true);
        FirebaseDatabase.getInstance().getReference("constantes").child("version").keepSynced(true);
        FirebaseDatabase.getInstance().getReference("momentos").keepSynced(true);
        FirebaseDatabase.getInstance().getReference("tiempos").keepSynced(true);
        FirebaseMessaging.getInstance().subscribeToTopic("general");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    "canal_coro_alta",
                    "Notificaciones del Coro",
                    NotificationManager.IMPORTANCE_HIGH
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }

        SharedPreferences pref = getSharedPreferences("theme_pref", MODE_PRIVATE);
        boolean isDarkMode = pref.getBoolean("is_dark_mode", false);
        AppCompatDelegate.setDefaultNightMode(isDarkMode ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
    }
}
