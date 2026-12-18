package com.pacosotelo.coro.repository;

// import android.net.Uri;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.Task;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
// import com.google.firebase.storage.FirebaseStorage;
// import com.google.firebase.storage.StorageReference;
// import com.google.firebase.storage.UploadTask;
import com.pacosotelo.coro.modelos.Grupo;
import com.pacosotelo.coro.modelos.Usuario;

import java.util.HashMap;
import java.util.Map;

public class GruposRepository {

    public interface AdminCheckCallback {
        void onResult(boolean esAdmin);
        void onError(@NonNull String message);
    }

    private FirebaseDatabase database;
    private DatabaseReference gruposRef;
    private DatabaseReference usuariosRef;
    // Subida de foto de perfil deshabilitada temporalmente
    // private FirebaseStorage storage;

    public GruposRepository() {
        database = FirebaseDatabase.getInstance();
        gruposRef = database.getReference("grupos");
        usuariosRef = database.getReference("usuarios");
        // storage = FirebaseStorage.getInstance();
    }

    public DatabaseReference getUsuariosRef() {
        return usuariosRef;
    }

    public DatabaseReference getGruposRef() {
        return gruposRef;
    }

    public DatabaseReference getAdminsRef(String grupoUuid) {
        return gruposRef.child(grupoUuid).child("admins");
    }

    public DatabaseReference getMiembrosRef(String grupoUuid) {
        return gruposRef.child(grupoUuid).child("miembros");
    }

    public Task<Void> createGrupo(Grupo grupo) {
        return gruposRef.child(grupo.getUuid()).setValue(grupo);
    }

    public Task<Void> addMiembroToGrupo(String grupoUuid, String userUid) {
        return gruposRef.child(grupoUuid).child("miembros").child(userUid).setValue(true);
    }

    public Task<Void> removeMiembroFromGrupo(String grupoUuid, String userUid) {
        return gruposRef.child(grupoUuid).child("miembros").child(userUid).removeValue();
    }

    public Task<Void> addAdminToGrupo(String grupoUuid, String userUid) {
        return gruposRef.child(grupoUuid).child("admins").child(userUid).setValue(true);
    }

    public Task<Void> removeAdminFromGrupo(String grupoUuid, String userUid) {
        return gruposRef.child(grupoUuid).child("admins").child(userUid).removeValue();
    }

    public Task<Void> addExpulsadoToGrupo(String grupoUuid, String userUid) {
        return gruposRef.child(grupoUuid).child("expulsados").child(userUid).setValue(true);
    }

    public Task<Void> removeExpulsadoFromGrupo(String grupoUuid, String userUid) {
        return gruposRef.child(grupoUuid).child("expulsados").child(userUid).removeValue();
    }

    public void verificarEsAdmin(String grupoId, String uid, @NonNull AdminCheckCallback callback) {
        if (grupoId == null || grupoId.trim().isEmpty() || uid == null || uid.trim().isEmpty()) {
            callback.onResult(false);
            return;
        }
        final String cleanUid = uid.trim();
        gruposRef.child(grupoId.trim()).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    callback.onResult(false);
                    return;
                }
                String adminId = snapshot.child("admin_id").getValue(String.class);
                boolean esCoAdmin = snapshot.child("admins").hasChild(cleanUid);
                callback.onResult(cleanUid.equals(adminId) || esCoAdmin || adminId == null);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError("Error de permisos al verificar administrador");
            }
        });
    }

    public Task<DataSnapshot> getUsuario(String uid) {
        return usuariosRef.child(uid).get();
    }

    public Task<Void> updateUsuarioCampos(String uid, Map<String, Object> updates) {
        return usuariosRef.child(uid).updateChildren(updates);
    }

    // Subida de foto de perfil deshabilitada temporalmente
    /*
    public UploadTask uploadUserPhoto(String userId, Uri fileUri) {
        StorageReference photoRef = storage.getReference().child("Fotos").child("IMG-USER-" + userId);
        return photoRef.putFile(fileUri);
    }

    public Task<Uri> getPhotoDownloadUrl(String userId) {
        StorageReference photoRef = storage.getReference().child("Fotos").child("IMG-USER-" + userId);
        return photoRef.getDownloadUrl();
    }
    */
}
