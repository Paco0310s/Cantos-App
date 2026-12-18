package com.pacosotelo.coro.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.modelos.Canto;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Gestiona los cantos favoritos:
 * - Si el usuario tiene sesión iniciada, guarda los IDs en Firebase (usuarios/{uid}/favoritos/{cantoId}).
 * - Si el usuario no tiene cuenta (invitado), guarda los cantos localmente en SharedPreferences.
 * - Al iniciar sesión o crear cuenta, migra automáticamente los favoritos locales a Firebase.
 */
public final class FavoritosManager {

    private static final String PREFS_NAME = "favoritos_locales_prefs";
    private static final String KEY_FAVORITOS_JSON = "favoritos_json";
    private static final String TAG = "FavoritosManager";
    private static final Set<String> togglingIds = Collections.synchronizedSet(new HashSet<>());

    private FavoritosManager() {
    }

    public interface Callback<T> {
        void onResult(T result);
    }

    public static boolean isGuest() {
        return FirebaseAuth.getInstance().getCurrentUser() == null;
    }

    private static DatabaseReference getUserFavoritosRef(@NonNull String uid) {
        return FirebaseDatabase.getInstance()
                .getReference("usuarios")
                .child(uid)
                .child("favoritos");
    }

    /**
     * Comprueba si un canto está en favoritos (Firebase si hay sesión, local si es invitado).
     */
    public static void isFavorite(@NonNull Context context, @NonNull String cantoId, @NonNull Callback<Boolean> callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onResult(getLocalFavoritosMap(context).containsKey(cantoId));
            return;
        }

        getUserFavoritosRef(user.getUid()).child(cantoId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                callback.onResult(snapshot.exists() && Boolean.TRUE.equals(snapshot.getValue(Boolean.class)));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onResult(false);
            }
        });
    }

    /**
     * Agrega o quita un canto de favoritos y devuelve el nuevo estado (true = agregado, false = quitado).
     */
    public static void toggleFavorite(@NonNull Context context, @NonNull Canto canto, @NonNull Callback<Boolean> callback) {
        if (canto.getId() == null || canto.getId().trim().isEmpty()) {
            callback.onResult(false);
            return;
        }

        final String cantoId = canto.getId();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            Map<String, Canto> map = getLocalFavoritosMap(context);
            boolean newState;
            if (map.containsKey(cantoId)) {
                map.remove(cantoId);
                newState = false;
            } else {
                map.put(cantoId, canto);
                newState = true;
            }
            saveLocalFavoritosMap(context, map);
            callback.onResult(newState);
            return;
        }

        if (!togglingIds.add(cantoId)) {
            return;
        }
        DatabaseReference favRef = getUserFavoritosRef(user.getUid()).child(cantoId);
        favRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                boolean exists = snapshot.exists() && Boolean.TRUE.equals(snapshot.getValue(Boolean.class));
                boolean newState = !exists;
                Task<Void> op = newState ? favRef.setValue(true) : favRef.removeValue();
                op.addOnFailureListener(e -> Log.w(TAG, "Error actualizando favorito " + cantoId, e));
                togglingIds.remove(cantoId);
                callback.onResult(newState);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                togglingIds.remove(cantoId);
                callback.onResult(false);
            }
        });
    }

    /**
     * Obtiene la lista completa de cantos favoritos ordenada alfabéticamente.
     */
    public static void getFavoriteCantos(@NonNull Context context, @NonNull Callback<List<Canto>> callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            List<Canto> list = new ArrayList<>(getLocalFavoritosMap(context).values());
            TextoHelper.ordenarPorNombre(list, Canto::getNombre);
            callback.onResult(list);
            return;
        }

        getUserFavoritosRef(user.getUid()).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<String> ids = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    if (Boolean.TRUE.equals(child.getValue(Boolean.class)) && child.getKey() != null) {
                        ids.add(child.getKey());
                    }
                }

                if (ids.isEmpty()) {
                    callback.onResult(new ArrayList<>());
                    return;
                }

                DatabaseReference cantosRef = FirebaseDatabase.getInstance().getReference("cantos");
                List<Canto> result = Collections.synchronizedList(new ArrayList<>());
                AtomicInteger pending = new AtomicInteger(ids.size());

                for (String id : ids) {
                    cantosRef.child(id).get().addOnCompleteListener(task -> {
                        if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                            try {
                                Canto c = task.getResult().getValue(Canto.class);
                                if (c != null) {
                                    if (c.getId() == null || c.getId().isEmpty()) {
                                        c.setId(id);
                                    }
                                    result.add(c);
                                }
                            } catch (Exception e) {
                                Log.e(TAG, "Error al parsear canto favorito: " + id, e);
                            }
                        }
                        if (pending.decrementAndGet() == 0) {
                            List<Canto> sorted = new ArrayList<>(result);
                            TextoHelper.ordenarPorNombre(sorted, Canto::getNombre);
                            callback.onResult(sorted);
                        }
                    });
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onResult(new ArrayList<>());
            }
        });
    }

    /**
     * Si el usuario tenía favoritos guardados localmente antes de crear cuenta o iniciar sesión,
     * los sube a su nodo en Firebase y limpia el almacenamiento local de invitado.
     */
    public static void migrateLocalFavoritesToUser(@NonNull Context context, @NonNull String uid) {
        if (uid.trim().isEmpty()) return;

        Map<String, Canto> localMap = getLocalFavoritosMap(context);
        if (localMap.isEmpty()) return;

        Map<String, Object> updates = new HashMap<>();
        for (String id : localMap.keySet()) {
            updates.put(id, true);
        }

        getUserFavoritosRef(uid).updateChildren(updates)
                .addOnSuccessListener(unused -> {
                    clearLocalFavorites(context);
                    Log.d(TAG, "Migrados " + updates.size() + " favoritos locales a Firebase.");
                })
                .addOnFailureListener(e -> Log.e(TAG, "Error migrando favoritos locales", e));
    }

    public static void clearLocalFavorites(@NonNull Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().remove(KEY_FAVORITOS_JSON).apply();
    }

    private static Map<String, Canto> getLocalFavoritosMap(@NonNull Context context) {
        Map<String, Canto> map = new LinkedHashMap<>();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_FAVORITOS_JSON, "[]");

        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                Canto c = cantoFromJson(obj);
                if (c.getId() != null && !c.getId().isEmpty()) {
                    map.put(c.getId(), c);
                }
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error leyendo favoritos locales", e);
        }
        return map;
    }

    private static void saveLocalFavoritosMap(@NonNull Context context, @NonNull Map<String, Canto> map) {
        JSONArray array = new JSONArray();
        for (Canto c : map.values()) {
            try {
                array.put(cantoToJson(c));
            } catch (JSONException e) {
                Log.e(TAG, "Error serializando canto favorito", e);
            }
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_FAVORITOS_JSON, array.toString()).apply();
    }

    private static JSONObject cantoToJson(@NonNull Canto c) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", c.getId() != null ? c.getId() : "");
        obj.put("nombre", c.getNombre() != null ? c.getNombre() : "");
        obj.put("letra", c.getLetra() != null ? c.getLetra() : "");
        obj.put("autor", c.getAutor() != null ? c.getAutor() : "");
        obj.put("tono", c.getTono() != null ? c.getTono() : "");
        obj.put("grupo_id", c.getGrupo_id() != null ? c.getGrupo_id() : "");
        obj.put("app", c.getApp() != null ? c.getApp() : "");

        JSONArray momentosArr = new JSONArray();
        if (c.getMomentos() != null) {
            for (String m : c.getMomentos()) momentosArr.put(m);
        }
        obj.put("momentos", momentosArr);

        JSONArray tiemposArr = new JSONArray();
        if (c.getTiempos() != null) {
            for (String t : c.getTiempos()) tiemposArr.put(t);
        }
        obj.put("tiempos", tiemposArr);
        return obj;
    }

    private static String optCleanString(@NonNull JSONObject obj, @NonNull String key) {
        return obj.isNull(key) ? "" : obj.optString(key, "");
    }

    private static Canto cantoFromJson(@NonNull JSONObject obj) {
        Canto c = new Canto();
        c.setId(optCleanString(obj, "id"));
        c.setNombre(optCleanString(obj, "nombre"));
        c.setLetra(optCleanString(obj, "letra"));
        c.setAutor(optCleanString(obj, "autor"));
        c.setTono(optCleanString(obj, "tono"));
        c.setGrupo_id(optCleanString(obj, "grupo_id"));
        c.setApp(optCleanString(obj, "app"));

        ArrayList<String> momentos = new ArrayList<>();
        JSONArray mArr = obj.optJSONArray("momentos");
        if (mArr != null) {
            for (int i = 0; i < mArr.length(); i++) {
                String val = mArr.isNull(i) ? "" : mArr.optString(i, "");
                if (!val.isEmpty()) momentos.add(val);
            }
        }
        c.setMomentos(momentos);

        ArrayList<String> tiempos = new ArrayList<>();
        JSONArray tArr = obj.optJSONArray("tiempos");
        if (tArr != null) {
            for (int i = 0; i < tArr.length(); i++) {
                String val = tArr.isNull(i) ? "" : tArr.optString(i, "");
                if (!val.isEmpty()) tiempos.add(val);
            }
        }
        c.setTiempos(tiempos);
        return c;
    }
}
