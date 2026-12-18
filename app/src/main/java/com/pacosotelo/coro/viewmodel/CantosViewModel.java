package com.pacosotelo.coro.viewmodel;

import android.app.Application;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.android.gms.tasks.Task;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.repository.CantosRepository;
import com.pacosotelo.coro.tools.NetworkHelper;
import com.pacosotelo.coro.tools.TextoHelper;

import java.util.ArrayList;
import java.util.List;

public class CantosViewModel extends AndroidViewModel {
    private CantosRepository cantosRepository;

    private MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private MutableLiveData<List<Canto>> cantosLiveData = new MutableLiveData<>();
    private MutableLiveData<List<String>> momentosLiveData = new MutableLiveData<>();
    private MutableLiveData<List<String>> tiemposLiveData = new MutableLiveData<>();
    private MutableLiveData<Boolean> deleteSuccess = new MutableLiveData<>();

    private String lastGrupoId = "";
    private Query activeCantosQuery;
    private ValueEventListener activeCantosListener;
    private boolean deleting = false;

    public CantosViewModel(@NonNull Application application) {
        super(application);
        cantosRepository = new CantosRepository();
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<List<Canto>> getCantos() {
        return cantosLiveData;
    }

    public LiveData<List<String>> getMomentos() {
        return momentosLiveData;
    }

    public LiveData<List<String>> getTiempos() {
        return tiemposLiveData;
    }

    public LiveData<Boolean> getDeleteSuccess() {
        return deleteSuccess;
    }

    public void clearErrorMessage() {
        errorMessage.setValue(null);
    }

    public void loadCantosByGrupo(String grupoId) {
        if (grupoId == null || grupoId.trim().isEmpty()) {
            isLoading.setValue(false);
            return;
        }

        if (grupoId.equals(lastGrupoId) && activeCantosListener != null) {
            return;
        }

        if (!grupoId.equals(lastGrupoId)) {
            cantosLiveData.setValue(new ArrayList<>());
            isLoading.setValue(true);
        }

        stopListeningCantos();

        lastGrupoId = grupoId;
        if (cantosLiveData.getValue() == null || cantosLiveData.getValue().isEmpty()) {
            isLoading.setValue(true);
        }

        activeCantosQuery = cantosRepository.getCantosQueryByGrupo(grupoId);
        activeCantosListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                isLoading.setValue(false);
                List<Canto> lista = new ArrayList<>();
                for (DataSnapshot objSnap : snapshot.getChildren()) {
                    if (objSnap != null) {
                        try {
                            Canto c = objSnap.getValue(Canto.class);
                            if (c != null && c.getId() != null) {
                                lista.add(c);
                            }
                        } catch (Exception e) {
                            Log.e("CantosViewModel", "Error al parsear canto en tiempo real (ignorado para prevenir crash): " + objSnap.getKey(), e);
                        }
                    }
                }
                TextoHelper.ordenarPorNombre(lista, Canto::getNombre);
                cantosLiveData.setValue(lista);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                isLoading.setValue(false);
                errorMessage.setValue("Error al escuchar cantos en tiempo real: " + error.getMessage());
            }
        };

        activeCantosQuery.addValueEventListener(activeCantosListener);
    }

    public void stopListeningCantos() {
        if (activeCantosQuery != null && activeCantosListener != null) {
            cantosRepository.removeListener(activeCantosQuery, activeCantosListener);
            activeCantosQuery = null;
            activeCantosListener = null;
        }
    }

    public interface ErrorCallback {
        void onError(@NonNull String message);
    }

    public void loadMomentosYTiempos() {
        cantosRepository.getMomentosRef().addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<String> lista = new ArrayList<>();
                for (DataSnapshot objSnap : snapshot.getChildren()) {
                    Object val = objSnap.child("momento").getValue();
                    if (val != null) {
                        lista.add(val.toString());
                    }
                }
                momentosLiveData.setValue(lista);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("CantosViewModel", "Error cargando momentos: " + error.getMessage());
            }
        });

        cantosRepository.getTiemposRef().addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<String> lista = new ArrayList<>();
                for (DataSnapshot objSnap : snapshot.getChildren()) {
                    Object val = objSnap.child("tiempo").getValue();
                    if (val != null) {
                        lista.add(val.toString());
                    }
                }
                tiemposLiveData.setValue(lista);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("CantosViewModel", "Error cargando tiempos: " + error.getMessage());
            }
        });
    }

    public void saveCanto(@NonNull Canto canto, @Nullable ErrorCallback onFailure) {
        cantosRepository.saveCanto(canto).addOnFailureListener(e -> {
            String msg = e.getMessage() != null ? e.getMessage() : "Error desconocido";
            if (onFailure != null) {
                onFailure.onError(msg);
            } else {
                errorMessage.setValue("Error al guardar: " + msg);
            }
        });
    }

    public void deleteCanto(Canto canto, String eliminadoPorUid) {
        if (deleting) {
            return;
        }
        if (canto == null || canto.getId() == null || canto.getId().trim().isEmpty()) {
            errorMessage.setValue("Canto inválido para eliminar");
            return;
        }
        deleting = true;
        isLoading.setValue(true);
        Task<Void> task = cantosRepository.deleteCantoConRespaldo(canto, eliminadoPorUid);
        if (NetworkHelper.isNetworkAvailable(getApplication())) {
            task.addOnSuccessListener(unused -> {
                deleting = false;
                isLoading.setValue(false);
                deleteSuccess.setValue(true);
            }).addOnFailureListener(e -> {
                deleting = false;
                isLoading.setValue(false);
                errorMessage.setValue("No se pudo eliminar el canto en el servidor: " + e.getMessage());
            });
        } else {
            task.addOnFailureListener(e -> Toast.makeText(
                    getApplication(),
                    "No se pudo eliminar el canto en el servidor: " + e.getMessage(),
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
        stopListeningCantos();
    }
}
