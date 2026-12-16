package com.pacosotelo.coro.viewmodel;

// import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.messaging.FirebaseMessaging;
import com.pacosotelo.coro.modelos.Grupo;
import com.pacosotelo.coro.modelos.Usuario;
import com.pacosotelo.coro.repository.GruposRepository;
import com.pacosotelo.coro.tools.Constantes;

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

public class GruposViewModel extends ViewModel {
    private GruposRepository gruposRepository;

    private MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private MutableLiveData<List<Grupo>> gruposLiveData = new MutableLiveData<>();
    private MutableLiveData<Usuario> usuarioLiveData = new MutableLiveData<>();
    private MutableLiveData<Boolean> groupOperationSuccess = new MutableLiveData<>();
    private MutableLiveData<String> groupCreatedMessage = new MutableLiveData<>();
    // Subida de foto de perfil deshabilitada temporalmente
    // private MutableLiveData<String> photoUploadSuccess = new MutableLiveData<>();

    private ValueEventListener userListener;
    private final Map<String, ValueEventListener> grupoListeners = new HashMap<>();
    private final Map<String, Grupo> gruposMap = new HashMap<>();

    public GruposViewModel() {
        gruposRepository = new GruposRepository();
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
        if (uid == null || uid.isEmpty()) return;

        if (userListener != null) {
            return;
        }

        isLoading.setValue(true);
        userListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                isLoading.setValue(false);
                if (snapshot.exists()) {
                    Usuario u = snapshot.getValue(Usuario.class);
                    if (u != null) {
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

        gruposRepository.getUsuariosRef().child(uid).addValueEventListener(userListener);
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
                                Map<String, Object> updates = new HashMap<>();
                                updates.put("grupos", nuevosGrupos);
                                updates.put("grupoActual", nuevoGrupoActual);
                                gruposRepository.updateUsuarioCampos(myUid, updates);
                                FirebaseMessaging.getInstance().unsubscribeFromTopic("grupo_" + gUuid);
                            }
                            gruposMap.remove(gUuid);
                            List<Grupo> lista = new ArrayList<>(gruposMap.values());
                            sortGrupos(lista);
                            gruposLiveData.setValue(lista);
                            return;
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
                    sortGrupos(lista);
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
        if (userListener != null && usuarioLiveData.getValue() != null) {
            gruposRepository.getUsuariosRef().child(usuarioLiveData.getValue().getUid()).removeEventListener(userListener);
            userListener = null;
        }
        for (Map.Entry<String, ValueEventListener> entry : grupoListeners.entrySet()) {
            gruposRepository.getGruposRef().child(entry.getKey()).removeEventListener(entry.getValue());
        }
        grupoListeners.clear();
        gruposMap.clear();
    }

    public void setGrupoActual(Usuario usuario, String nuevoGrupoId) {
        usuario.setGrupoActual(nuevoGrupoId);
        Map<String, Object> updates = new HashMap<>();
        updates.put("grupoActual", nuevoGrupoId);
        gruposRepository.updateUsuarioCampos(usuario.getUid(), updates).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                FirebaseMessaging.getInstance().subscribeToTopic("grupo_" + nuevoGrupoId);
                groupOperationSuccess.setValue(true);
            } else {
                errorMessage.setValue("Error al cambiar de grupo");
            }
        });
    }

    public void crearNuevoGrupo(Usuario usuario, String nombreGrupo) {
        if (usuario == null || usuario.getUid() == null) {
            errorMessage.setValue("Error: Usuario no válido");
            return;
        }

        isLoading.setValue(true);
        String uuid = UUID.randomUUID().toString();
        String codigo = generarCodigoAleatorio();

        Grupo nuevoGrupo = new Grupo(uuid, nombreGrupo, codigo, usuario.getUid());

        gruposRepository.createGrupo(nuevoGrupo).addOnCompleteListener(createTask -> {
            if (createTask.isSuccessful()) {
                ArrayList<String> userGrupos = usuario.getGrupos();
                if (userGrupos == null) {
                    userGrupos = new ArrayList<>();
                }
                if (!userGrupos.contains(uuid)) {
                    userGrupos.add(uuid);
                }
                usuario.setGrupos(userGrupos);
                usuario.setGrupoActual(uuid);

                gruposRepository.addMiembroToGrupo(uuid, usuario.getUid());
                gruposRepository.addAdminToGrupo(uuid, usuario.getUid());

                Map<String, Object> updates = new HashMap<>();
                updates.put("grupos", userGrupos);
                updates.put("grupoActual", uuid);

                gruposRepository.updateUsuarioCampos(usuario.getUid(), updates).addOnCompleteListener(updateTask -> {
                    isLoading.setValue(false);
                    if (updateTask.isSuccessful()) {
                        Constantes.usuario = usuario;
                        Constantes.GRUPO_SELECCIONADO = uuid;
                        FirebaseMessaging.getInstance().subscribeToTopic("grupo_" + uuid);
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
        if (usuario == null || usuario.getUid() == null) {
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
                            grupoEncontrado = g;
                            break;
                        }
                    }

                    if (grupoEncontrado != null) {
                        ArrayList<String> userGrupos = usuario.getGrupos();
                        if (userGrupos == null) {
                            userGrupos = new ArrayList<>();
                        }
                        if (userGrupos.contains(grupoEncontrado.getUuid())) {
                            isLoading.setValue(false);
                            errorMessage.setValue("Ya eres miembro de este grupo");
                            return;
                        }

                        userGrupos.add(grupoEncontrado.getUuid());
                        usuario.setGrupos(userGrupos);
                        usuario.setGrupoActual(grupoEncontrado.getUuid());

                        final Grupo finalGrupoEncontrado = grupoEncontrado;
                        
                        // Guardar en la base de datos de manera secuencial (primero actualizar usuario, luego grupo)
                        Map<String, Object> updates = new HashMap<>();
                        updates.put("grupos", userGrupos);
                        updates.put("grupoActual", grupoEncontrado.getUuid());

                        gruposRepository.updateUsuarioCampos(usuario.getUid(), updates).addOnCompleteListener(updateTask -> {
                            if (updateTask.isSuccessful()) {
                                gruposRepository.removeExpulsadoFromGrupo(finalGrupoEncontrado.getUuid(), usuario.getUid());
                                gruposRepository.addMiembroToGrupo(finalGrupoEncontrado.getUuid(), usuario.getUid())
                                    .addOnCompleteListener(memberTask -> {
                                        isLoading.setValue(false);
                                        Constantes.usuario = usuario;
                                        Constantes.GRUPO_SELECCIONADO = finalGrupoEncontrado.getUuid();
                                        FirebaseMessaging.getInstance().subscribeToTopic("grupo_" + finalGrupoEncontrado.getUuid());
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

    private void sortGrupos(List<Grupo> lista) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            lista.sort((o1, o2) -> {
                String nombre1 = o1.getNombre() != null ? o1.getNombre() : "";
                String nombre2 = o2.getNombre() != null ? o2.getNombre() : "";
                return nombre1.compareToIgnoreCase(nombre2);
            });
        } else {
            Collections.sort(lista, (o1, o2) -> {
                String nombre1 = o1.getNombre() != null ? o1.getNombre() : "";
                String nombre2 = o2.getNombre() != null ? o2.getNombre() : "";
                return nombre1.compareToIgnoreCase(nombre2);
            });
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        stopListening();
    }
}
