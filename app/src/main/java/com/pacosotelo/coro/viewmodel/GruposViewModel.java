package com.pacosotelo.coro.viewmodel;

// import android.net.Uri;
import android.app.Application;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.modelos.Grupo;
import com.pacosotelo.coro.modelos.Usuario;
import com.pacosotelo.coro.repository.AppConfigRepository;
import com.pacosotelo.coro.repository.GruposRepository;
import com.pacosotelo.coro.tools.Constantes;
import com.pacosotelo.coro.tools.GrupoActivoManager;
import com.pacosotelo.coro.tools.TextoHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class GruposViewModel extends AndroidViewModel {
    private GruposRepository gruposRepository;
    private AppConfigRepository appConfigRepository;

    private MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private MutableLiveData<List<Grupo>> gruposLiveData = new MutableLiveData<>();
    private MutableLiveData<Usuario> usuarioLiveData = new MutableLiveData<>();
    private MutableLiveData<Boolean> groupOperationSuccess = new MutableLiveData<>();
    private MutableLiveData<String> groupCreatedMessage = new MutableLiveData<>();
    private MutableLiveData<Boolean> isAdminApp = new MutableLiveData<>(false);
    // Subida de foto de perfil deshabilitada temporalmente
    // private MutableLiveData<String> photoUploadSuccess = new MutableLiveData<>();

    private String listeningUid;
    private ValueEventListener userListener;
    private final Map<String, ValueEventListener> grupoListeners = new HashMap<>();
    private final Map<String, Grupo> gruposMap = new HashMap<>();

    public GruposViewModel(@NonNull Application application) {
        super(application);
        gruposRepository = new GruposRepository();
        appConfigRepository = new AppConfigRepository();
    }

    public LiveData<Boolean> getIsAdminApp() {
        return isAdminApp;
    }

    public void verificarAdminApp(String uid) {
        appConfigRepository.verificarAdminApp(uid, result -> isAdminApp.setValue(result));
    }

    public void verificarEsAdmin(String grupoId, String uid, @NonNull GruposRepository.AdminCheckCallback callback) {
        gruposRepository.verificarEsAdmin(grupoId, uid, callback);
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<List<Grupo>> getGrupos() {
        return gruposLiveData;
    }

    public LiveData<Usuario> getUsuarioLiveData() {
        return usuarioLiveData;
    }

    public LiveData<Boolean> getGroupOperationSuccess() {
        return groupOperationSuccess;
    }

    public LiveData<String> getGroupCreatedMessage() {
        return groupCreatedMessage;
    }

    public void clearGroupCreatedMessage() {
        groupCreatedMessage.setValue(null);
    }

    public void clearGroupOperationSuccess() {
        groupOperationSuccess.setValue(null);
    }

    public void clearErrorMessage() {
        errorMessage.setValue(null);
    }

    // Subida de foto de perfil deshabilitada temporalmente
    /*
    public LiveData<String> getPhotoUploadSuccess() {
        return photoUploadSuccess;
    }
    */

    public void startListeningUsuario(String uid) {
        if (uid == null || uid.trim().isEmpty()) return;
        final String cleanUid = uid.trim();

        if (userListener != null) {
            if (cleanUid.equals(listeningUid)) {
                return;
            }
            stopListening();
        }

        listeningUid = cleanUid;
        GrupoActivoManager.keepUserSynced(cleanUid, true);
        isLoading.setValue(true);
        userListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                isLoading.setValue(false);
                if (snapshot.exists()) {
                    Usuario u = snapshot.getValue(Usuario.class);
                    if (u != null) {
                        if (u.getUid() == null || u.getUid().trim().isEmpty()) {
                            u.setUid(cleanUid);
                        }
                        GrupoActivoManager.normalizarYSincronizar(getApplication(), u, true);
                        usuarioLiveData.setValue(u);
                        startListeningGrupos(u);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                isLoading.setValue(false);
                // Silenciamos este error ya que suele ocurrir intencionalmente al cerrar sesión
            }
        };

        gruposRepository.getUsuariosRef().child(cleanUid).addValueEventListener(userListener);
    }

    private void startListeningGrupos(Usuario usuario) {
        List<String> userGroupIds = (usuario != null && usuario.getGrupos() != null)
                ? usuario.getGrupos()
                : Collections.emptyList();

        Set<String> activeSet = new HashSet<>(userGroupIds);

        // Detener listeners de grupos a los que el usuario ya no pertenece
        Iterator<Map.Entry<String, ValueEventListener>> it = grupoListeners.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ValueEventListener> entry = it.next();
            if (!activeSet.contains(entry.getKey())) {
                gruposRepository.getGruposRef().child(entry.getKey()).removeEventListener(entry.getValue());
                gruposMap.remove(entry.getKey());
                it.remove();
            }
        }

        if (activeSet.isEmpty()) {
            gruposMap.clear();
            gruposLiveData.setValue(new ArrayList<>());
            return;
        }

        for (final String gUuid : activeSet) {
            if (gUuid == null || gUuid.trim().isEmpty() || grupoListeners.containsKey(gUuid)) {
                continue;
            }

            ValueEventListener listener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (snapshot.exists()) {
                        Usuario currentUsuario = usuarioLiveData.getValue();
                        String myUid = currentUsuario != null ? currentUsuario.getUid() : null;
                        if (myUid != null && snapshot.child("expulsados").hasChild(myUid)) {
                            ArrayList<String> nuevosGrupos = currentUsuario.getGrupos() != null
                                    ? new ArrayList<>(currentUsuario.getGrupos())
                                    : new ArrayList<>();
                            boolean changed = nuevosGrupos.remove(gUuid);
                            String nuevoGrupoActual = currentUsuario.getGrupoActual();
                            if (gUuid.equals(nuevoGrupoActual) || (!nuevosGrupos.isEmpty() && (nuevoGrupoActual == null || !nuevosGrupos.contains(nuevoGrupoActual)))) {
                                nuevoGrupoActual = nuevosGrupos.isEmpty() ? "" : nuevosGrupos.get(0);
                                changed = true;
                            } else if (nuevosGrupos.isEmpty() && nuevoGrupoActual != null && !nuevoGrupoActual.isEmpty()) {
                                nuevoGrupoActual = "";
                                changed = true;
                            }
                            if (changed) {
                                currentUsuario.setGrupos(nuevosGrupos);
                                currentUsuario.setGrupoActual(nuevoGrupoActual);
                                Constantes.usuario = currentUsuario;
                                GrupoActivoManager.save(getApplication(), myUid, nuevoGrupoActual);
                                Map<String, Object> updates = new HashMap<>();
                                updates.put("grupos", nuevosGrupos);
                                updates.put("grupoActual", nuevoGrupoActual);
                                gruposRepository.updateUsuarioCampos(myUid, updates);
                                GrupoActivoManager.desuscribirDeGrupo(getApplication(), gUuid);
                            }
                            gruposMap.remove(gUuid);
                            List<Grupo> lista = new ArrayList<>(gruposMap.values());
                            TextoHelper.ordenarPorNombre(lista, Grupo::getNombre);
                            gruposLiveData.setValue(lista);
                            return;
                        }

                        // Auto-registrar usuarios antiguos en grupos/{id}/miembros/{uid} (si no fueron expulsados)
                        if (myUid != null && !myUid.trim().isEmpty() && !snapshot.child("miembros").hasChild(myUid)) {
                            gruposRepository.addMiembroToGrupo(gUuid, myUid);
                        }

                        Grupo g = snapshot.getValue(Grupo.class);
                        if (g != null) {
                            if (g.getUuid() == null || g.getUuid().isEmpty()) {
                                g.setUuid(gUuid);
                            }
                            gruposMap.put(gUuid, g);
                        }
                    } else {
                        gruposMap.remove(gUuid);
                    }
                    List<Grupo> lista = new ArrayList<>(gruposMap.values());
                    TextoHelper.ordenarPorNombre(lista, Grupo::getNombre);
                    gruposLiveData.setValue(lista);
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    // Silenciado intencionalmente ante cierre de sesión o cambio de permisos
                }
            };

            grupoListeners.put(gUuid, listener);
            gruposRepository.getGruposRef().child(gUuid).addValueEventListener(listener);
        }
    }

    public void stopListening() {
        String uidToDetach = listeningUid;
        if ((uidToDetach == null || uidToDetach.isEmpty()) && usuarioLiveData.getValue() != null) {
            uidToDetach = usuarioLiveData.getValue().getUid();
        }
        if (userListener != null && uidToDetach != null && !uidToDetach.isEmpty()) {
            gruposRepository.getUsuariosRef().child(uidToDetach).removeEventListener(userListener);
            userListener = null;
        }
        listeningUid = null;
        for (Map.Entry<String, ValueEventListener> entry : grupoListeners.entrySet()) {
            gruposRepository.getGruposRef().child(entry.getKey()).removeEventListener(entry.getValue());
        }
        grupoListeners.clear();
        gruposMap.clear();
    }

    private Usuario resolverUsuarioMasReciente(Usuario candidato) {
        Usuario live = usuarioLiveData.getValue();
        if (live != null && candidato != null && live.getUid() != null && live.getUid().equals(candidato.getUid())) {
            return live;
        }
        return candidato;
    }

    public void setGrupoActual(Usuario usuario, String nuevoGrupoId) {
        Usuario base = resolverUsuarioMasReciente(usuario);
        if (base == null || base.getUid() == null || base.getUid().trim().isEmpty()) {
            errorMessage.setValue("Error: Usuario no válido");
            return;
        }
        String cleanGrupoId = nuevoGrupoId != null ? nuevoGrupoId.trim() : "";
        if (cleanGrupoId.isEmpty()) {
            errorMessage.setValue("Error: Grupo no válido");
            return;
        }
        base.setGrupoActual(cleanGrupoId);
        GrupoActivoManager.save(getApplication(), base.getUid(), cleanGrupoId);
        Map<String, Object> updates = new HashMap<>();
        updates.put("grupoActual", cleanGrupoId);
        gruposRepository.updateUsuarioCampos(base.getUid(), updates).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                GrupoActivoManager.suscribirAGrupo(getApplication(), cleanGrupoId);
                groupOperationSuccess.setValue(true);
            } else {
                errorMessage.setValue("Error al cambiar de grupo");
            }
        });
    }

    public void crearNuevoGrupo(Usuario usuario, String nombreGrupo) {
        Usuario base = resolverUsuarioMasReciente(usuario);
        if (base == null || base.getUid() == null || base.getUid().trim().isEmpty()) {
            errorMessage.setValue("Error: Usuario no válido");
            return;
        }

        isLoading.setValue(true);
        String uuid = UUID.randomUUID().toString();
        String codigo = generarCodigoAleatorio();

        Grupo nuevoGrupo = new Grupo(uuid, nombreGrupo, codigo, base.getUid());

        gruposRepository.createGrupo(nuevoGrupo).addOnCompleteListener(createTask -> {
            if (createTask.isSuccessful()) {
                ArrayList<String> userGrupos = base.getGrupos() != null
                        ? new ArrayList<>(base.getGrupos())
                        : new ArrayList<>();
                if (!userGrupos.contains(uuid)) {
                    userGrupos.add(uuid);
                }
                base.setGrupos(userGrupos);
                base.setGrupoActual(uuid);

                gruposRepository.addMiembroToGrupo(uuid, base.getUid());
                gruposRepository.addAdminToGrupo(uuid, base.getUid());

                Map<String, Object> updates = new HashMap<>();
                updates.put("grupos", userGrupos);
                updates.put("grupoActual", uuid);

                gruposRepository.updateUsuarioCampos(base.getUid(), updates).addOnCompleteListener(updateTask -> {
                    isLoading.setValue(false);
                    if (updateTask.isSuccessful()) {
                        Constantes.usuario = base;
                        GrupoActivoManager.save(getApplication(), base.getUid(), uuid);
                        GrupoActivoManager.suscribirAGrupo(getApplication(), uuid);
                        groupCreatedMessage.setValue("Grupo '" + nombreGrupo + "' creado exitosamente\nCódigo: " + codigo);
                        groupOperationSuccess.setValue(true);
                    } else {
                        errorMessage.setValue("Error al actualizar grupos de usuario");
                    }
                });
            } else {
                isLoading.setValue(false);
                errorMessage.setValue("Error al crear el grupo en Firebase");
            }
        });
    }

    public void unirseAGrupo(Usuario usuario, String codigo) {
        Usuario base = resolverUsuarioMasReciente(usuario);
        if (base == null || base.getUid() == null || base.getUid().trim().isEmpty()) {
            errorMessage.setValue("Error: Usuario no válido");
            return;
        }

        isLoading.setValue(true);
        gruposRepository.getGruposRef().orderByChild("codigo").equalTo(codigo).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    Grupo grupoEncontrado = null;
                    for (DataSnapshot child : snapshot.getChildren()) {
                        Grupo g = child.getValue(Grupo.class);
                        if (g != null && codigo.equalsIgnoreCase(g.getCodigo())) {
                            if (g.getUuid() == null || g.getUuid().trim().isEmpty()) {
                                g.setUuid(child.getKey());
                            }
                            grupoEncontrado = g;
                            break;
                        }
                    }

                    if (grupoEncontrado != null && grupoEncontrado.getUuid() != null && !grupoEncontrado.getUuid().trim().isEmpty()) {
                        final String grupoUuid = grupoEncontrado.getUuid().trim();
                        ArrayList<String> userGrupos = base.getGrupos() != null
                                ? new ArrayList<>(base.getGrupos())
                                : new ArrayList<>();
                        if (userGrupos.contains(grupoUuid)) {
                            base.setGrupoActual(grupoUuid);
                            GrupoActivoManager.save(getApplication(), base.getUid(), grupoUuid);
                            Map<String, Object> repairUpdates = new HashMap<>();
                            repairUpdates.put("grupoActual", grupoUuid);
                            gruposRepository.updateUsuarioCampos(base.getUid(), repairUpdates);
                            isLoading.setValue(false);
                            errorMessage.setValue("Ya eres miembro de este grupo");
                            return;
                        }

                        userGrupos.add(grupoUuid);
                        base.setGrupos(userGrupos);
                        base.setGrupoActual(grupoUuid);

                        final Grupo finalGrupoEncontrado = grupoEncontrado;
                        
                        // Guardar en la base de datos de manera secuencial (primero actualizar usuario, luego grupo)
                        Map<String, Object> updates = new HashMap<>();
                        updates.put("grupos", userGrupos);
                        updates.put("grupoActual", grupoUuid);

                        gruposRepository.updateUsuarioCampos(base.getUid(), updates).addOnCompleteListener(updateTask -> {
                            if (updateTask.isSuccessful()) {
                                gruposRepository.removeExpulsadoFromGrupo(grupoUuid, base.getUid());
                                gruposRepository.addMiembroToGrupo(grupoUuid, base.getUid())
                                    .addOnCompleteListener(memberTask -> {
                                        isLoading.setValue(false);
                                        Constantes.usuario = base;
                                        GrupoActivoManager.save(getApplication(), base.getUid(), grupoUuid);
                                        GrupoActivoManager.suscribirAGrupo(getApplication(), grupoUuid);
                                        groupCreatedMessage.setValue("Te has unido al grupo '" + finalGrupoEncontrado.getNombre() + "'");
                                        groupOperationSuccess.setValue(true);
                                    });
                            } else {
                                isLoading.setValue(false);
                                errorMessage.setValue("Error al unirse al grupo: " + (updateTask.getException() != null ? updateTask.getException().getMessage() : "Desconocido"));
                            }
                        });
                    } else {
                        isLoading.setValue(false);
                        errorMessage.setValue("No se encontró un grupo con el código: " + codigo);
                    }
                } else {
                    isLoading.setValue(false);
                    errorMessage.setValue("No se encontró un grupo con el código: " + codigo);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                isLoading.setValue(false);
                errorMessage.setValue("Error de permisos al buscar el grupo");
            }
        });
    }

    // Subida de foto de perfil deshabilitada temporalmente
    /*
    public void uploadUserPhoto(Usuario usuario, Uri photoUri) {
        isLoading.setValue(true);
        gruposRepository.uploadUserPhoto(usuario.getUid(), photoUri).addOnSuccessListener(taskSnapshot -> {
            gruposRepository.getPhotoDownloadUrl(usuario.getUid()).addOnSuccessListener(uri -> {
                usuario.setFoto(uri.toString());
                Map<String, Object> updates = new HashMap<>();
                updates.put("foto", uri.toString());
                gruposRepository.updateUsuarioCampos(usuario.getUid(), updates).addOnCompleteListener(task -> {
                    isLoading.setValue(false);
                    if (task.isSuccessful()) {
                        photoUploadSuccess.setValue(uri.toString());
                    } else {
                        errorMessage.setValue("Error al actualizar foto de perfil");
                    }
                });
            }).addOnFailureListener(e -> {
                isLoading.setValue(false);
                errorMessage.setValue("Error al obtener URL de la foto");
            });
        }).addOnFailureListener(e -> {
            isLoading.setValue(false);
            errorMessage.setValue("Error al subir la imagen");
        });
    }
    */

    private String generarCodigoAleatorio() {
        String caracteres = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder codigo = new StringBuilder();
        Random random = new Random();
        for (int i = 0; i < 6; i++) {
            codigo.append(caracteres.charAt(random.nextInt(caracteres.length())));
        }
        return codigo.toString();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        stopListening();
    }
}
