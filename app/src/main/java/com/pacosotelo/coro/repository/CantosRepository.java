package com.pacosotelo.coro.repository;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.tools.FechaHelper;
import com.pacosotelo.coro.tools.TextoHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CantosRepository {

    public interface CantosCallback {
        void onSuccess(@NonNull List<Canto> cantos);
        void onError(@NonNull String message);
    }

    private static final String TAG = "CantosRepository";
    private FirebaseDatabase database;
    private DatabaseReference cantosRef;
    private DatabaseReference momentosRef;
    private DatabaseReference tiemposRef;

    public CantosRepository() {
        database = FirebaseDatabase.getInstance();
        cantosRef = database.getReference("cantos");
        momentosRef = database.getReference("momentos");
        tiemposRef = database.getReference("tiempos");
    }

    public Query getCantosQueryByGrupo(String grupoId) {
        return cantosRef.orderByChild("grupo_id").equalTo(grupoId);
    }

    public void loadCantosByGrupoOnce(String grupoId, @NonNull CantosCallback callback) {
        if (grupoId == null || grupoId.trim().isEmpty()) {
            callback.onSuccess(new ArrayList<>());
            return;
        }
        getCantosQueryByGrupo(grupoId.trim()).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<Canto> cantos = new ArrayList<>();
                for (DataSnapshot objSnap : snapshot.getChildren()) {
                    if (objSnap == null) continue;
                    try {
                        Canto c = objSnap.getValue(Canto.class);
                        if (c != null) {
                            if (c.getId() == null || c.getId().trim().isEmpty()) {
                                c.setId(objSnap.getKey());
                            }
                            cantos.add(c);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error parseando canto " + objSnap.getKey(), e);
                    }
                }
                TextoHelper.ordenarPorNombre(cantos, Canto::getNombre);
                callback.onSuccess(cantos);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Error cargando cantos del grupo: " + error.getMessage());
                callback.onError("Error al cargar cantos: " + error.getMessage());
            }
        });
    }

    public void removeListener(Query query, ValueEventListener listener) {
        if (query != null && listener != null) {
            query.removeEventListener(listener);
        }
    }

    public Task<Void> saveCanto(Canto canto) {
        return cantosRef.child(canto.getId()).setValue(canto);
    }

    public Task<Void> deleteCantoConRespaldo(Canto canto, String eliminadoPorUid) {
        if (canto == null || canto.getId() == null || canto.getId().trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Canto o ID inválido"));
        }

        canto.setEliminado_por(eliminadoPorUid);
        canto.setFecha_eliminacion(FechaHelper.ahoraIso());

        String backupKey = canto.getId() + "_" + System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("cantos/" + canto.getId(), null);
        updates.put("cantos_eliminados/" + backupKey, canto);

        return database.getReference().updateChildren(updates);
    }

    public DatabaseReference getMomentosRef() {
        return momentosRef;
    }

    public DatabaseReference getTiemposRef() {
        return tiemposRef;
    }
}
