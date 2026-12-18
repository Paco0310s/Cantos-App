package com.pacosotelo.coro.repository;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

/**
 * Repositorio para configuración global de la app (hijos específicos de "constantes"
 * para no requerir lectura sobre el nodo padre ni exponer "admins_app").
 */
public class AppConfigRepository {

    public static final class AppConfig {
        public final boolean mantenimiento;
        public final int versionMinima;
        public final boolean hasMantenimiento;
        public final boolean hasVersion;

        public AppConfig(boolean mantenimiento, int versionMinima, boolean hasMantenimiento, boolean hasVersion) {
            this.mantenimiento = mantenimiento;
            this.versionMinima = versionMinima;
            this.hasMantenimiento = hasMantenimiento;
            this.hasVersion = hasVersion;
        }
    }

    public interface ConfigCallback {
        void onLoaded(@NonNull AppConfig config);
        void onError(@NonNull String message);
    }

    public interface AdminAppCallback {
        void onResult(boolean esAdminApp);
    }

    private interface ValueCallback {
        void onValue(Object value);
        void onError(String message);
    }

    private final DatabaseReference constantesRef;

    public AppConfigRepository() {
        this.constantesRef = FirebaseDatabase.getInstance().getReference("constantes");
    }

    public void loadAppConfig(@NonNull ConfigCallback callback) {
        leerConFallbackCache(constantesRef.child("mantenimiento"), new ValueCallback() {
            @Override
            public void onValue(Object mantVal) {
                boolean hasMant = mantVal != null;
                boolean mant = hasMant && Boolean.parseBoolean(mantVal.toString());
                if (mant) {
                    callback.onLoaded(new AppConfig(true, 0, true, false));
                    return;
                }

                leerConFallbackCache(constantesRef.child("version"), new ValueCallback() {
                    @Override
                    public void onValue(Object verVal) {
                        boolean hasVer = false;
                        int version = 0;
                        if (verVal != null) {
                            try {
                                version = Integer.parseInt(verVal.toString());
                                hasVer = true;
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        callback.onLoaded(new AppConfig(false, version, hasMant, hasVer));
                    }

                    @Override
                    public void onError(String message) {
                        callback.onError(message);
                    }
                });
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    private void leerConFallbackCache(@NonNull DatabaseReference ref, @NonNull ValueCallback callback) {
        ref.get().addOnCompleteListener(task -> {
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                callback.onValue(task.getResult().getValue());
            } else {
                ref.addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            callback.onValue(snapshot.getValue());
                        } else {
                            String msg = (task.getException() != null && task.getException().getMessage() != null)
                                    ? task.getException().getMessage()
                                    : "Sin conexión";
                            callback.onError(msg);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onError(error.getMessage());
                    }
                });
            }
        });
    }

    public void verificarAdminApp(String uid, @NonNull AdminAppCallback callback) {
        if (uid == null || uid.trim().isEmpty()) {
            callback.onResult(false);
            return;
        }
        constantesRef.child("admins_app").child(uid.trim()).get()
                .addOnSuccessListener(snapshot -> {
                    boolean esAdmin = snapshot.exists() && Boolean.TRUE.equals(snapshot.getValue(Boolean.class));
                    callback.onResult(esAdmin);
                })
                .addOnFailureListener(e -> callback.onResult(false));
    }
}
