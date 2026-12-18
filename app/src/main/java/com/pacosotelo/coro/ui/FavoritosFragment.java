package com.pacosotelo.coro.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SearchView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.tools.AdaptadorCantos;
import com.pacosotelo.coro.tools.FavoritosManager;
import com.pacosotelo.coro.tools.MenuHelper;
import com.pacosotelo.coro.tools.TextoHelper;

import java.util.ArrayList;
import java.util.List;

public class FavoritosFragment extends Fragment {

    private final List<Canto> listaFavoritos = new ArrayList<>();
    private final List<Canto> listaFiltrada = new ArrayList<>();
    private RecyclerView rvFavoritos;
    private AdaptadorCantos adapter;
    private ProgressBar pbFavoritos;
    private View containerSinFavoritos;
    private String textoBusqueda = "";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_favoritos, container, false);

        rvFavoritos = root.findViewById(R.id.listaFavoritos);
        pbFavoritos = root.findViewById(R.id.pbFavoritos);
        containerSinFavoritos = root.findViewById(R.id.containerSinFavoritos);

        adapter = new AdaptadorCantos(listaFiltrada, getActivity());
        rvFavoritos.setHasFixedSize(true);
        rvFavoritos.setLayoutManager(new LinearLayoutManager(getActivity()));
        rvFavoritos.setAdapter(adapter);
        if (containerSinFavoritos != null && (!listaFavoritos.isEmpty() || !listaFiltrada.isEmpty())) {
            containerSinFavoritos.setVisibility(View.GONE);
        }

        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        cargarFavoritos();
    }

    private void cargarFavoritos() {
        if (getContext() == null) return;
        pbFavoritos.setVisibility(View.VISIBLE);
        if (containerSinFavoritos != null) containerSinFavoritos.setVisibility(View.GONE);

        FavoritosManager.getFavoriteCantos(requireContext(), cantos -> {
            if (!isAdded()) return;
            pbFavoritos.setVisibility(View.GONE);
            listaFavoritos.clear();
            listaFavoritos.addAll(cantos);
            filtrar(textoBusqueda);
        });
    }

    private void filtrar(String s) {
        textoBusqueda = s != null ? s : "";
        listaFiltrada.clear();

        String q = TextoHelper.quitaDiacriticos(textoBusqueda.trim().toLowerCase());
        for (Canto c : listaFavoritos) {
            if (c == null || c.getNombre() == null) continue;
            if (q.isEmpty() || TextoHelper.quitaDiacriticos(c.getNombre().toLowerCase()).contains(q)) {
                listaFiltrada.add(c);
            }
        }

        if (adapter != null) {
            adapter.actualizarLista(new ArrayList<>(listaFiltrada));
        }

        boolean sinFavoritos = listaFavoritos.isEmpty() && listaFiltrada.isEmpty();
        if (containerSinFavoritos != null) {
            containerSinFavoritos.setVisibility(sinFavoritos ? View.VISIBLE : View.GONE);
        }
        if (rvFavoritos != null) {
            rvFavoritos.setVisibility(sinFavoritos ? View.GONE : View.VISIBLE);
        }
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.menu_lista_favoritos, menu);

        MenuItem item = menu.findItem(R.id.buscar);
        SearchView buscador = (SearchView) item.getActionView();
        if (buscador != null) {
            buscador.setQueryHint(getString(R.string.buscar));
            buscador.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    return false;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    filtrar(newText);
                    return true;
                }
            });
        }

        MenuItem cerrarSesionItem = menu.findItem(R.id.cerrarSesion);
        if (cerrarSesionItem != null && FavoritosManager.isGuest()) {
            cerrarSesionItem.setTitle("Iniciar sesión");
        }

        super.onCreateOptionsMenu(menu, inflater);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.info) {
            MenuHelper.alertaAcercaDe(getActivity());
            return true;
        } else if (itemId == R.id.cerrarSesion) {
            MenuHelper.cerrarSesion(getActivity());
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
