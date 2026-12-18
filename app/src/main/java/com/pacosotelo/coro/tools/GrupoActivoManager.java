package com.pacosotelo.coro.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.messaging.FirebaseMessaging;
import com.pacosotelo.coro.modelos.Usuario;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Fuente centralizada y resiliente para el grupo activo del usuario.
 * - Mantiene sincronizado usuarios/{uid} en Firebase (keepSynced) junto con respaldo en SharedPreferences por uid.
 * - Auto-repara inconsistencias entre usuario.grupos y usuario.grupoActual.
 * - Recupera el grupo ante process death o recreación de Activities antes de mostrar errores.
 */
public final class GrupoActivoManager {

    private static final String TAG = "GrupoActivoManager";
    private static final String PREFS_NAME = "grupo_activo_prefs";
    private static final String KEY_UID = "uid";
    private static final String KEY_GRUPO_ID = "grupo_id";
    private static final String KEY_SUBSCRIBED_GRUPOS = "subscribed_grupos";

    private static String syncedUid = null;

    public interface GrupoCallback {
        void onResolved(@NonNull String grupoId);
    }

    public interface UsuarioCallback {
        void onResolved(@Nullable Usuario usuario);
    }

    private GrupoActivoManager() {
    }

    public static synchronized void keepUserSynced(@Nullable String uid, boolean synced) {
        DatabaseReference usuariosRef = FirebaseDatabase.getInstance().getReference("usuarios");
        String cleanUid = clean(uid);

        if (!synced || cleanUid.isEmpty()) {
            if (syncedUid != null && !syncedUid.isEmpty()) {
                try {
                    usuariosRef.child(syncedUid).keepSynced(false);
                } catch (Exception e) {
                    Log.w(TAG, "No se pudo desactivar keepSynced para " + syncedUid, e);
                }
                syncedUid = null;
            }
            return;
        }

        if (cleanUid.equals(syncedUid)) {
            return;
        }

        if (syncedUid != null && !syncedUid.isEmpty()) {
            try {
                usuariosRef.child(syncedUid).keepSynced(false);
            } catch (Exception e) {
                Log.w(TAG, "No se pudo desactivar keepSynced anterior para " + syncedUid, e);
            }
        }

        try {
            usuariosRef.child(cleanUid).keepSynced(true);
            syncedUid = cleanUid;
        } catch (Exception e) {
            Log.w(TAG, "No se pudo activar keepSynced para " + cleanUid, e);
        }
    }

    public static void save(@Nullable Context context, @Nullable String uid, @Nullable String grupoId) {
        String cleanUid = clean(uid);
        String cleanGrupo = clean(grupoId);

        Constantes.GRUPO_SELECCIONADO = cleanGrupo;

        if (context == null || cleanUid.isEmpty()) {
            return;
        }

        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_UID, cleanUid)
                .putString(KEY_GRUPO_ID, cleanGrupo)
                .apply();
    }

    public static void clear(@Nullable Context context) {
        Constantes.usuario = null;
        Constantes.GRUPO_SELECCIONADO = "";
        keepUserSynced(null, false);

        if (context == null) {
            return;
        }

        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear().apply();
    }

    public static synchronized void suscribirAGrupo(@Nullable Context context, @Nullable String grupoId) {
        String cleanId = clean(grupoId);
        if (cleanId.isEmpty()) return;

        if (context != null) {
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            Set<String> existing = prefs.getStringSet(KEY_SUBSCRIBED_GRUPOS, Collections.emptySet());
            if (existing != null && existing.contains(cleanId)) {
                return;
            }
            Set<String> updated = existing != null ? new HashSet<>(existing) : new HashSet<>();
            updated.add(cleanId);
            prefs.edit().putStringSet(KEY_SUBSCRIBED_GRUPOS, updated).apply();
        }
        FirebaseMessaging.getInstance().subscribeToTopic("grupo_" + cleanId);
    }

    public static synchronized void desuscribirDeGrupo(@Nullable Context context, @Nullable String grupoId) {
        String cleanId = clean(grupoId);
        if (cleanId.isEmpty()) return;

        FirebaseMessaging.getInstance().unsubscribeFromTopic("grupo_" + cleanId);
        if (context != null) {
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            Set<String> existing = prefs.getStringSet(KEY_SUBSCRIBED_GRUPOS, Collections.emptySet());
            if (existing != null && existing.contains(cleanId)) {
                Set<String> updated = new HashSet<>(existing);
                updated.remove(cleanId);
                prefs.edit().putStringSet(KEY_SUBSCRIBED_GRUPOS, updated).apply();
            }
        }
    }

    public static synchronized void desuscribirTodosLosGrupos(@Nullable Context context) {
        Set<String> ids = new HashSet<>();
        if (context != null) {
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            Set<String> saved = prefs.getStringSet(KEY_SUBSCRIBED_GRUPOS, Collections.emptySet());
            if (saved != null) {
                ids.addAll(saved);
            }
            prefs.edit().remove(KEY_SUBSCRIBED_GRUPOS).apply();
        }
        if (Constantes.usuario != null) {
            if (Constantes.usuario.getGrupos() != null) {
                for (String g : Constantes.usuario.getGrupos()) {
                    String cleanId = clean(g);
                    if (!cleanId.isEmpty()) ids.add(cleanId);
                }
            }
            String actual = clean(Constantes.usuario.getGrupoActual());
            if (!actual.isEmpty()) ids.add(actual);
        }
        String cached = clean(Constantes.GRUPO_SELECCIONADO);
        if (!cached.isEmpty()) ids.add(cached);

        FirebaseMessaging messaging = FirebaseMessaging.getInstance();
        for (String id : ids) {
            String cleanId = clean(id);
            if (!cleanId.isEmpty()) {
                messaging.unsubscribeFromTopic("grupo_" + cleanId);
            }
        }
    }

    @NonNull
    public static String getCached(@Nullable Context context) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return "";
        }

        String currentUid = clean(currentUser.getUid());
        String enMemoria = clean(Constantes.GRUPO_SELECCIONADO);
        if (!enMemoria.isEmpty()) {
            boolean usuarioCoincide = Constantes.usuario == null
                    || clean(Constantes.usuario.getUid()).isEmpty()
                    || currentUid.equals(clean(Constantes.usuario.getUid()));
            if (usuarioCoincide) {
                return enMemoria;
            }
        }

        if (context != null && !currentUid.isEmpty()) {
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String savedUid = clean(prefs.getString(KEY_UID, ""));
            String savedGrupo = clean(prefs.getString(KEY_GRUPO_ID, ""));
            if (currentUid.equals(savedUid) && !savedGrupo.isEmpty()) {
                Constantes.GRUPO_SELECCIONADO = savedGrupo;
                return savedGrupo;
            }
        }

        return "";
    }

    /**
     * Normaliza grupos y grupoActual del Usuario:
     * - Si tiene grupos pero grupoActual está vacío o no pertenece a la lista, selecciona grupos.get(0).
     * - Si tiene grupoActual pero grupos está vacío, agrega grupoActual a grupos.
     * - Opcionalmente persiste la auto-reparación en Firebase.
     * - Actualiza Constantes.usuario, Constantes.GRUPO_SELECCIONADO y SharedPreferences.
     */
    @NonNull
    public static String normalizarYSincronizar(
            @Nullable Context context,
            @Nullable Usuario usuario,
            boolean persistRepairToFirebase
    ) {
        if (usuario == null) {
            return "";
        }

        String uid = clean(usuario.getUid());
        if (uid.isEmpty()) {
            FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();
            if (fbUser != null) {
                uid = clean(fbUser.getUid());
                usuario.setUid(uid);
            }
        }

        LinkedHashSet<String> cleanSet = new LinkedHashSet<>();
        boolean listNeededCleaning = false;
        if (usuario.getGrupos() != null) {
            for (String raw : usuario.getGrupos()) {
                String g = clean(raw);
                if (!g.isEmpty()) {
                    if (!cleanSet.add(g)) {
                        listNeededCleaning = true;
                    }
                } else {
                    listNeededCleaning = true;
                }
            }
        }
        ArrayList<String> cleanGrupos = new ArrayList<>(cleanSet);

        String originalGrupoActual = usuario.getGrupoActual();
        String cleanGrupoActual = clean(originalGrupoActual);
        boolean repaired = listNeededCleaning;

        if (!cleanGrupos.isEmpty()) {
            if (cleanGrupoActual.isEmpty() || !cleanGrupos.contains(cleanGrupoActual)) {
                cleanGrupoActual = cleanGrupos.get(0);
                repaired = true;
            }
        } else if (!cleanGrupoActual.isEmpty()) {
            cleanGrupos.add(cleanGrupoActual);
            repaired = true;
        }

        if (originalGrupoActual == null && cleanGrupoActual.isEmpty()) {
            // Sin grupos y grupoActual null: no hace falta escribir en Firebase
        } else if (!cleanGrupoActual.equals(originalGrupoActual)) {
            repaired = true;
        }

        usuario.setGrupos(cleanGrupos);
        usuario.setGrupoActual(cleanGrupoActual);

        if (repaired && persistRepairToFirebase && !uid.isEmpty()) {
            Map<String, Object> updates = new HashMap<>();
            updates.put("grupos", cleanGrupos);
            updates.put("grupoActual", cleanGrupoActual);
            FirebaseDatabase.getInstance()
                    .getReference("usuarios")
                    .child(uid)
                    .updateChildren(updates)
                    .addOnFailureListener(e -> Log.w(TAG, "No se pudo persistir auto-reparación de grupo", e));
        }

        Constantes.usuario = usuario;
        save(context, uid, cleanGrupoActual);
        return cleanGrupoActual;
    }

    /**
     * Resuelve el grupo activo usando una única cadena de 2 pasos:
     * 1. Caché local (Constantes.GRUPO_SELECCIONADO / SharedPreferences del uid actual).
     * 2. Lectura directa de Firebase usuarios/{uid} (caché persistente + servidor) con auto-reparación.
     */
    public static void resolveGrupoActivo(
            @Nullable Context context,
            @NonNull GrupoCallback callback
    ) {
        String cached = getCached(context);
        if (!cached.isEmpty()) {
            callback.onResolved(cached);
            return;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            callback.onResolved("");
            return;
        }

        final String uid = clean(currentUser.getUid());
        if (uid.isEmpty()) {
            callback.onResolved("");
            return;
        }

        final Context appContext = context != null ? context.getApplicationContext() : null;
        keepUserSynced(uid, true);

        FirebaseDatabase.getInstance()
                .getReference("usuarios")
                .child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            Usuario u = snapshot.getValue(Usuario.class);
                            if (u != null) {
                                if (clean(u.getUid()).isEmpty()) {
                                    u.setUid(uid);
                                }
                                callback.onResolved(normalizarYSincronizar(appContext, u, true));
                                return;
                            }
                        }
                        callback.onResolved("");
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.w(TAG, "Error consultando usuarios/" + uid + ": " + error.getMessage());
                        callback.onResolved("");
                    }
                });
    }

    /**
     * Obtiene el Usuario completo actual (sin perder su lista de grupos en caso de process death).
     */
    public static void resolveUsuarioActivo(
            @Nullable Context context,
            @NonNull UsuarioCallback callback
    ) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            callback.onResolved(null);
            return;
        }

        final String uid = clean(currentUser.getUid());
        if (Constantes.usuario != null && uid.equals(clean(Constantes.usuario.getUid()))) {
            callback.onResolved(Constantes.usuario);
            return;
        }

        final Context appContext = context != null ? context.getApplicationContext() : null;
        keepUserSynced(uid, true);

        FirebaseDatabase.getInstance()
                .getReference("usuarios")
                .child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        Usuario u = snapshot.exists() ? snapshot.getValue(Usuario.class) : null;
                        if (u == null) {
                            u = new Usuario();
                            u.setUid(uid);
                            u.setEmail(currentUser.getEmail() != null ? currentUser.getEmail() : "");
                            u.setNombre(currentUser.getDisplayName() != null ? currentUser.getDisplayName() : "");
                        } else if (clean(u.getUid()).isEmpty()) {
                            u.setUid(uid);
                        }
                        normalizarYSincronizar(appContext, u, true);
                        callback.onResolved(u);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Usuario fallback = new Usuario();
                        fallback.setUid(uid);
                        fallback.setEmail(currentUser.getEmail() != null ? currentUser.getEmail() : "");
                        fallback.setNombre(currentUser.getDisplayName() != null ? currentUser.getDisplayName() : "");
                        callback.onResolved(fallback);
                    }
                });
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value != null ? value.trim() : "";
    }
}
