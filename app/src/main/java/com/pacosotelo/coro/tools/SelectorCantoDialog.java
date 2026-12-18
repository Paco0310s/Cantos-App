package com.pacosotelo.coro.tools;

import android.app.Activity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SearchView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.repository.CantosRepository;
import com.pacosotelo.coro.viewmodel.EsquemasViewModel;

import java.util.ArrayList;
import java.util.List;

/**
 * Diálogo reutilizable con buscador para seleccionar un canto del grupo activo
 * (usado en NuevoEsquemaActivity).
 */
public final class SelectorCantoDialog {

    public interface OnCantoSelectedListener {
        void onCantoSelected(@NonNull Canto canto);
    }

    private SelectorCantoDialog() {
    }

    public static void mostrar(
            @NonNull Activity activity,
            @NonNull String grupoId,
            @NonNull EsquemasViewModel esquemasViewModel,
            @NonNull OnCantoSelectedListener listener
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity, R.style.CustomMaterialDialog);
        builder.setTitle(activity.getString(R.string.titulo_selecciona_canto));

        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_searchable_list, null);
        SearchView sv = dialogView.findViewById(R.id.dialogSearchView);
        ListView lv = dialogView.findViewById(R.id.dialogListView);

        ArrayAdapter<Canto> arrayAdapter = new ArrayAdapter<>(activity, R.layout.item_canto_esquema, R.id.textView);
        lv.setAdapter(arrayAdapter);

        final List<Canto> listaRespaldo = new ArrayList<>();

        esquemasViewModel.loadCantosParaSelector(grupoId, new CantosRepository.CantosCallback() {
            @Override
            public void onSuccess(@NonNull List<Canto> cantos) {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                listaRespaldo.clear();
                listaRespaldo.addAll(cantos);
                filtrar(sv != null && sv.getQuery() != null ? sv.getQuery().toString() : "", listaRespaldo, arrayAdapter);
            }

            @Override
            public void onError(@NonNull String message) {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
                }
            }
        });

        if (sv != null) {
            sv.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    return false;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    filtrar(newText, listaRespaldo, arrayAdapter);
                    return true;
                }
            });
        }

        AlertDialog dialog = builder.setView(dialogView)
                .setNegativeButton(activity.getString(R.string.cancelar), (d, which) -> d.dismiss())
                .create();

        lv.setOnItemClickListener((parent, view, position, id) -> {
            Canto seleccionado = arrayAdapter.getItem(position);
            if (seleccionado != null) {
                listener.onCantoSelected(seleccionado);
            }
            dialog.dismiss();
        });

        dialog.show();
    }

    private static void filtrar(String rawQuery, List<Canto> respaldo, ArrayAdapter<Canto> adapter) {
        String q = TextoHelper.normalizarBusqueda(rawQuery);
        adapter.clear();
        if (q.isEmpty()) {
            adapter.addAll(respaldo);
        } else {
            for (Canto canto : respaldo) {
                if (canto != null && TextoHelper.normalizarBusqueda(canto.getNombre()).contains(q)) {
                    adapter.add(canto);
                }
            }
        }
        adapter.notifyDataSetChanged();
    }
}
