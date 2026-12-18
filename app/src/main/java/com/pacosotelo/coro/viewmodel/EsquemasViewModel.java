package com.pacosotelo.coro.viewmodel;

import android.app.Application;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.android.gms.tasks.Task;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.modelos.Esquema;
import com.pacosotelo.coro.repository.CantosRepository;
import com.pacosotelo.coro.repository.EsquemasRepository;
import com.pacosotelo.coro.tools.NetworkHelper;
import com.pacosotelo.coro.tools.TextoHelper;

import java.util.ArrayList;
import java.util.List;

public class EsquemasViewModel extends AndroidViewModel {
    private EsquemasRepository esquemasRepository;
    private CantosRepository cantosRepository;

    private MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private MutableLiveData<List<Esquema>> esquemasLiveData = new MutableLiveData<>();
    private MutableLiveData<Boolean> saveSuccess = new MutableLiveData<>();
    private MutableLiveData<Boolean> deleteSuccess = new MutableLiveData<>();

    private String lastGrupoId = "";
    private Query activeEsquemasQuery;
    private ValueEventListener activeEsquemasListener;
    private boolean deleting = false;

    public EsquemasViewModel(@NonNull Application application) {
        super(application);
        esquemasRepository = new EsquemasRepository();
        cantosRepository = new CantosRepository();
    }

    public void loadCantosParaSelector(String grupoId, @NonNull CantosRepository.CantosCallback callback) {
        cantosRepository.loadCantosByGrupoOnce(grupoId, callback);
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<List<Esquema>> getEsquemas() {
        return esquemasLiveData;
    }

    public LiveData<Boolean> getSaveSuccess() {
        return saveSuccess;
    }

    public LiveData<Boolean> getDeleteSuccess() {
        return deleteSuccess;
    }

    public void clearErrorMessage() {
        errorMessage.setValue(null);
    }

    public void loadEsquemasByGrupo(String grupoId) {
        if (grupoId == null || grupoId.trim().isEmpty()) {
            isLoading.setValue(false);
            return;
        }

        if (grupoId.equals(lastGrupoId) && activeEsquemasListener != null) {
            return;
        }

        if (!grupoId.equals(lastGrupoId)) {
            esquemasLiveData.setValue(new ArrayList<>());
            isLoading.setValue(true);
        }

        stopListeningEsquemas();

        lastGrupoId = grupoId;
        if (esquemasLiveData.getValue() == null || esquemasLiveData.getValue().isEmpty()) {
            isLoading.setValue(true);
        }

        activeEsquemasQuery = esquemasRepository.getEsquemasQueryByGrupo(grupoId);
        activeEsquemasListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                isLoading.setValue(false);
                List<Esquema> lista = new ArrayList<>();
                for (DataSnapshot objSnap : snapshot.getChildren()) {
                    if (objSnap != null) {
                        try {
                            Esquema e = objSnap.getValue(Esquema.class);
                            if (e != null && e.getId() != null) {
                                lista.add(e);
                            }
                        } catch (Exception ex) {
                            Log.e("EsquemasViewModel", "Error al parsear esquema en tiempo real (ignorado para prevenir crash): " + objSnap.getKey(), ex);
                        }
                    }
                }
                TextoHelper.ordenarPorNombre(lista, Esquema::getNombre);
                esquemasLiveData.setValue(lista);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                isLoading.setValue(false);
                errorMessage.setValue("Error al escuchar esquemas en tiempo real: " + error.getMessage());
            }
        };

        activeEsquemasQuery.addValueEventListener(activeEsquemasListener);
    }

    public void stopListeningEsquemas() {
        if (activeEsquemasQuery != null && activeEsquemasListener != null) {
            esquemasRepository.removeListener(activeEsquemasQuery, activeEsquemasListener);
            activeEsquemasQuery = null;
            activeEsquemasListener = null;
        }
    }

    public void saveEsquema(Esquema esquema) {
        isLoading.setValue(true);
        esquemasRepository.saveEsquema(esquema)
                .addOnFailureListener(e -> {
                    String msg = "No se pudo guardar el esquema en el servidor: " + e.getMessage();
                    Toast.makeText(getApplication(), msg, Toast.LENGTH_LONG).show();
                });
        // Operación optimista (offline-first) para que la UI no se quede bloqueada sin internet
        isLoading.setValue(false);
        saveSuccess.setValue(true);
    }

    public void deleteEsquema(Esquema esquema, String eliminadoPorUid) {
        if (deleting) {
            return;
        }
        if (esquema == null || esquema.getId() == null || esquema.getId().trim().isEmpty()) {
            errorMessage.setValue("Esquema inválido para eliminar");
            return;
        }
        deleting = true;
        isLoading.setValue(true);
        Task<Void> task = esquemasRepository.deleteEsquemaConRespaldo(esquema, eliminadoPorUid);
        if (NetworkHelper.isNetworkAvailable(getApplication())) {
            task.addOnSuccessListener(unused -> {
                deleting = false;
                isLoading.setValue(false);
                deleteSuccess.setValue(true);
            }).addOnFailureListener(e -> {
                deleting = false;
                isLoading.setValue(false);
                errorMessage.setValue("No se pudo eliminar el esquema en el servidor: " + e.getMessage());
            });
        } else {
            task.addOnFailureListener(e -> Toast.makeText(
                    getApplication(),
                    "No se pudo eliminar el esquema en el servidor: " + e.getMessage(),
                    Toast.LENGTH_LONG
            ).show());
            deleting = false;
            isLoading.setValue(false);
            deleteSuccess.setValue(true);
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        stopListeningEsquemas();
    }
}
