package com.pacosotelo.coro.repository;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.tools.FechaHelper;

import java.util.HashMap;
import java.util.Map;

public class CantosRepository {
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

    public Task<DataSnapshot> getCantosByGrupo(String grupoId) {
        return cantosRef.orderByChild("grupo_id").equalTo(grupoId).get();
    }

    public Query getCantosQueryByGrupo(String grupoId) {
        return cantosRef.orderByChild("grupo_id").equalTo(grupoId);
    }

    public Task<DataSnapshot> getAllCantos() {
        return cantosRef.get();
    }

    public Query getAllCantosQuery() {
        return cantosRef;
    }

    public void removeListener(Query query, ValueEventListener listener) {
        if (query != null && listener != null) {
            query.removeEventListener(listener);
        }
    }

    public Task<Void> saveCanto(Canto canto) {
        return cantosRef.child(canto.getId()).setValue(canto);
    }

    public Task<Void> deleteCanto(String cantoId) {
        return cantosRef.child(cantoId).removeValue();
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

    public Task<DataSnapshot> getMomentos() {
        return momentosRef.get();
    }

    public Task<DataSnapshot> getTiempos() {
        return tiemposRef.get();
    }
}
