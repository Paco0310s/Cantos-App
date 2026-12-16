package com.pacosotelo.coro.repository;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.modelos.Esquema;
import com.pacosotelo.coro.tools.FechaHelper;

import java.util.HashMap;
import java.util.Map;

public class EsquemasRepository {
    private FirebaseDatabase database;
    private DatabaseReference esquemasRef;

    public EsquemasRepository() {
        database = FirebaseDatabase.getInstance();
        esquemasRef = database.getReference("esquemas-new");
    }

    public Task<DataSnapshot> getEsquemasByGrupo(String grupoId) {
        return esquemasRef.orderByChild("grupo_id").equalTo(grupoId).get();
    }

    public Query getEsquemasQueryByGrupo(String grupoId) {
        return esquemasRef.orderByChild("grupo_id").equalTo(grupoId);
    }

    public void removeListener(Query query, ValueEventListener listener) {
        if (query != null && listener != null) {
            query.removeEventListener(listener);
        }
    }

    public Task<Void> saveEsquema(Esquema esquema) {
        return esquemasRef.child(esquema.getId()).setValue(esquema);
    }

    public Task<Void> deleteEsquema(String esquemaId) {
        return esquemasRef.child(esquemaId).removeValue();
    }

    public Task<Void> deleteEsquemaConRespaldo(Esquema esquema, String eliminadoPorUid) {
        if (esquema == null || esquema.getId() == null || esquema.getId().trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Esquema o ID inválido"));
        }

        esquema.setEliminado_por(eliminadoPorUid);
        esquema.setFecha_eliminacion(FechaHelper.ahoraIso());

        String backupKey = esquema.getId() + "_" + System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("esquemas-new/" + esquema.getId(), null);
        updates.put("esquemas_eliminados/" + backupKey, esquema);

        return database.getReference().updateChildren(updates);
    }
}
