package com.pacosotelo.coro.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.modelos.Grupo;
import com.pacosotelo.coro.modelos.Usuario;
import com.pacosotelo.coro.repository.GruposRepository;
import com.pacosotelo.coro.tools.Constantes;
import com.pacosotelo.coro.tools.GrupoActivoManager;
import com.pacosotelo.coro.tools.TextoHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ViewModel para gestionar la lista de miembros y administradores de un grupo.
 */
public class MiembrosViewModel extends AndroidViewModel {

    private final GruposRepository gruposRepository;

    private final MutableLiveData<List<Usuario>> miembrosLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<String>> adminsLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> toastMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> salioDelGrupo = new MutableLiveData<>(false);

    private DatabaseReference grupoAdminsRef;
    private DatabaseReference grupoMiembrosRef;
    private ValueEventListener adminsListener;
    private ValueEventListener miembrosListener;
    private String listeningGrupoUuid;
    private boolean autoRegistroIntentado = false;

    public MiembrosViewModel(@NonNull Application application) {
        super(application);
        this.gruposRepository = new GruposRepository();
    }

    public LiveData<List<Usuario>> getMiembros() {
        return miembrosLiveData;
    }

    public LiveData<List<String>> getAdmins() {
        return adminsLiveData;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<String> getToastMessage() {
        return toastMessage;
    }

    public void clearToastMessage() {
        toastMessage.setValue(null);
    }

    public LiveData<Boolean> getSalioDelGrupo() {
        return salioDelGrupo;
    }

    public void startListening(@NonNull Grupo grupo, String currentUid) {
        if (grupo.getUuid() == null || grupo.getUuid().trim().isEmpty()) {
            return;
        }
        final String grupoUuid = grupo.getUuid().trim();
        if (grupoUuid.equals(listeningGrupoUuid) && adminsListener != null) {
            return;
        }

        stopListening();
        listeningGrupoUuid = grupoUuid;
        autoRegistroIntentado = false;
        isLoading.setValue(true);

        grupoAdminsRef = gruposRepository.getAdminsRef(grupoUuid);
        if (grupo.getAdmin_id() != null && Objects.equals(currentUid, grupo.getAdmin_id())) {
            gruposRepository.addAdminToGrupo(grupoUuid, grupo.getAdmin_id());
        }

        adminsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<String> admins = new ArrayList<>();
                if (snapshot.exists()) {
                    for (DataSnapshot child : snapshot.getChildren()) {
                        if (child.getKey() != null) {
                            admins.add(child.getKey());
                        }
                    }
                }
                if (grupo.getAdmin_id() != null && !admins.contains(grupo.getAdmin_id())) {
                    admins.add(grupo.getAdmin_id());
                }
                adminsLiveData.setValue(admins);

                if (miembrosListener == null) {
                    cargarMiembrosEnTiempoReal(grupo, grupoUuid, currentUid);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (miembrosListener == null) {
                    cargarMiembrosEnTiempoReal(grupo, grupoUuid, currentUid);
                }
            }
        };

        grupoAdminsRef.addValueEventListener(adminsListener);
    }

    private void cargarMiembrosEnTiempoReal(@NonNull Grupo grupo, @NonNull String grupoUuid, String currentUid) {
        if (grupoMiembrosRef != null && miembrosListener != null) {
            grupoMiembrosRef.removeEventListener(miembrosListener);
        }

        grupoMiembrosRef = gruposRepository.getMiembrosRef(grupoUuid);
        final String cleanCurrentUid = currentUid != null ? currentUid.trim() : "";

        miembrosListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<String> uids = new ArrayList<>();
                if (snapshot.exists()) {
                    for (DataSnapshot child : snapshot.getChildren()) {
                        if (child.getKey() != null) {
                            uids.add(child.getKey());
                        }
                    }
                }

                if (!autoRegistroIntentado && !cleanCurrentUid.isEmpty() && !uids.contains(cleanCurrentUid)) {
                    autoRegistroIntentado = true;
                    gruposRepository.getGruposRef()
                            .child(grupoUuid)
                            .child("expulsados")
                            .child(cleanCurrentUid)
                            .addListenerForSingleValueEvent(new ValueEventListener() {
                                @Override
                                public void onDataChange(@NonNull DataSnapshot expSnap) {
                                    if (!expSnap.exists() && grupoUuid.equals(listeningGrupoUuid)) {
                                        gruposRepository.addMiembroToGrupo(grupoUuid, cleanCurrentUid);
                                    }
                                }

                                @Override
                                public void onCancelled(@NonNull DatabaseError error) {
                                }
                            });
                }

                if (uids.isEmpty()) {
                    if (!cleanCurrentUid.isEmpty()) {
                        uids.add(cleanCurrentUid);
                    }
                    if (grupo.getAdmin_id() != null && !uids.contains(grupo.getAdmin_id())) {
                        uids.add(grupo.getAdmin_id());
                    }
                }

                if (uids.isEmpty()) {
                    miembrosLiveData.setValue(new ArrayList<>());
                    isLoading.setValue(false);
                    return;
                }

                final List<Usuario> cargados = new ArrayList<>();
                AtomicInteger pending = new AtomicInteger(uids.size());

                for (String uid : uids) {
                    gruposRepository.getUsuario(uid).addOnCompleteListener(task -> {
                        if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                            Usuario u = task.getResult().getValue(Usuario.class);
                            if (u != null) {
                                if (u.getUid() == null || u.getUid().trim().isEmpty()) {
                                    u.setUid(uid);
                                }
                                synchronized (cargados) {
                                    boolean yaExiste = false;
                                    for (Usuario existente : cargados) {
                                        if (existente != null && Objects.equals(existente.getUid(), u.getUid())) {
                                            yaExiste = true;
                                            break;
                                        }
                                    }
                                    if (!yaExiste) {
                                        cargados.add(u);
                                    }
                                }
                            }
                        }

                        if (pending.decrementAndGet() == 0) {
                            List<Usuario> ordenados = ordenarMiembros(cargados, grupo.getAdmin_id());
                            miembrosLiveData.postValue(ordenados);
                            isLoading.postValue(false);
                        }
                    });
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                isLoading.setValue(false);
                toastMessage.setValue("Error al cargar miembros: " + error.getMessage());
            }
        };

        grupoMiembrosRef.addValueEventListener(miembrosListener);
    }

    private List<Usuario> ordenarMiembros(List<Usuario> origen, String adminId) {
        List<Usuario> lista = new ArrayList<>(origen);
        TextoHelper.ordenarPorNombre(lista, Usuario::getNombre);

        Usuario adminUser = null;
        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i) != null && Objects.equals(lista.get(i).getUid(), adminId)) {
                adminUser = lista.remove(i);
                break;
            }
        }
        if (adminUser != null) {
            lista.add(0, adminUser);
        }
        return lista;
    }

    public void nombrarAdmin(@NonNull Grupo grupo, @NonNull Usuario miembro) {
        if (grupo.getUuid() == null || miembro.getUid() == null) return;
        gruposRepository.addAdminToGrupo(grupo.getUuid(), miembro.getUid())
                .addOnSuccessListener(aVoid -> toastMessage.setValue(miembro.getNombre() + " ahora es Administrador"))
                .addOnFailureListener(e -> toastMessage.setValue("Error al nombrar administrador"));
    }

    public void quitarAdmin(@NonNull Grupo grupo, @NonNull Usuario miembro) {
        if (grupo.getUuid() == null || miembro.getUid() == null) return;
        gruposRepository.removeAdminFromGrupo(grupo.getUuid(), miembro.getUid())
                .addOnSuccessListener(aVoid -> toastMessage.setValue("Permiso de administrador retirado"))
                .addOnFailureListener(e -> toastMessage.setValue("Error al retirar administrador"));
    }

    public void expulsarOSalir(@NonNull Grupo grupo, @NonNull Usuario miembro, String currentUid) {
        if (grupo.getUuid() == null || miembro.getUid() == null) return;
        final String grupoUuid = grupo.getUuid();
        final String miembroUid = miembro.getUid();
        final boolean esAutoSalida = currentUid != null && miembroUid.equals(currentUid);

        isLoading.setValue(true);
        List<String> adminsActuales = adminsLiveData.getValue();
        final boolean miembroEsAdmin = adminsActuales != null && adminsActuales.contains(miembroUid);

        if (esAutoSalida) {
            GrupoActivoManager.resolveUsuarioActivo(getApplication(), usuarioActual -> {
                Usuario base = (usuarioActual != null && miembroUid.equals(usuarioActual.getUid()))
                        ? usuarioActual
                        : miembro;
                ArrayList<String> gruposDelUsuario = base.getGrupos() != null
                        ? new ArrayList<>(base.getGrupos())
                        : new ArrayList<>();
                gruposDelUsuario.remove(grupoUuid);
                base.setGrupos(gruposDelUsuario);

                if (grupoUuid.equals(base.getGrupoActual())) {
                    base.setGrupoActual(gruposDelUsuario.isEmpty() ? "" : gruposDelUsuario.get(0));
                }

                Map<String, Object> updates = new HashMap<>();
                updates.put("grupos", gruposDelUsuario);
                updates.put("grupoActual", base.getGrupoActual());

                gruposRepository.updateUsuarioCampos(miembroUid, updates)
                        .addOnSuccessListener(aVoid -> {
                            if (miembroEsAdmin) {
                                gruposRepository.removeAdminFromGrupo(grupoUuid, miembroUid);
                            }
                            gruposRepository.removeMiembroFromGrupo(grupoUuid, miembroUid);
                            GrupoActivoManager.desuscribirDeGrupo(getApplication(), grupoUuid);
                            Constantes.usuario = base;
                            GrupoActivoManager.save(getApplication(), miembroUid, base.getGrupoActual());
                            toastMessage.setValue("Saliste del grupo");
                            salioDelGrupo.setValue(true);
                        })
                        .addOnFailureListener(e -> {
                            isLoading.setValue(false);
                            toastMessage.setValue("Error al salir del grupo");
                        });
            });
        } else {
            gruposRepository.removeAdminFromGrupo(grupoUuid, miembroUid);
            gruposRepository.addExpulsadoToGrupo(grupoUuid, miembroUid);
            gruposRepository.removeMiembroFromGrupo(grupoUuid, miembroUid)
                    .addOnSuccessListener(aVoid -> {
                        isLoading.setValue(false);
                        toastMessage.setValue(miembro.getNombre() + " fue expulsado del grupo");
                    })
                    .addOnFailureListener(e -> {
                        isLoading.setValue(false);
                        toastMessage.setValue("Error al expulsar: " + e.getMessage());
                    });
        }
    }

    public void stopListening() {
        if (grupoMiembrosRef != null && miembrosListener != null) {
            grupoMiembrosRef.removeEventListener(miembrosListener);
            miembrosListener = null;
        }
        if (grupoAdminsRef != null && adminsListener != null) {
            grupoAdminsRef.removeEventListener(adminsListener);
            adminsListener = null;
        }
        listeningGrupoUuid = null;
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        stopListening();
    }
}
