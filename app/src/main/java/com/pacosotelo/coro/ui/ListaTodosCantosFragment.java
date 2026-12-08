package com.pacosotelo.coro.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SearchView;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.tools.AdaptadorCantos;
import com.pacosotelo.coro.tools.FavoritosManager;
import com.pacosotelo.coro.tools.MenuHelper;
import com.pacosotelo.coro.tools.Transiciones;
import com.pacosotelo.coro.viewmodel.CantosViewModel;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

public class ListaTodosCantosFragment extends Fragment {
    private static final int FILTER_NONE = 0;
    private static final int FILTER_MOMENTO = 1;
    private static final int FILTER_TIEMPO = 2;
    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("[\\p{InCombiningDiacriticalMarks}]");

    private final List<Canto> listaCantos = new ArrayList<>();
    // Caché en memoria (no persistente) para permitir búsqueda y filtros sin reconsultar siempre
    private final List<Canto> listaCache = new ArrayList<>();
    private RecyclerView lista;
    private AdaptadorCantos adapter;
    private ProgressBar progressBar;
    private View containerSinInternet;
    private View containerInstruccion;
    private View containerSinResultados;
    private MaterialButton btnFiltroMomento;
    private MaterialButton btnFiltroTiempo;
    private MaterialButton btnLimpiarFiltros;
    private TextView tvResumenFiltros;
    private CantosViewModel cantosViewModel;

    private String ultimaBusqueda = "";
    private String momentoSeleccionado = null;
    private String tiempoSeleccionado = null;
    private int pendingDialogType = FILTER_NONE;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_lista_todos_cantos, container, false);

        cantosViewModel = new ViewModelProvider(this).get(CantosViewModel.class);

        lista = root.findViewById(R.id.listaTodosCantos);
        progressBar = root.findViewById(R.id.pbTodosCantos);
        containerSinInternet = root.findViewById(R.id.containerSinInternet);
        containerInstruccion = root.findViewById(R.id.containerInstruccion);
        containerSinResultados = root.findViewById(R.id.containerSinResultados);
        btnFiltroMomento = root.findViewById(R.id.btnFiltroMomento);
        btnFiltroTiempo = root.findViewById(R.id.btnFiltroTiempo);
        btnLimpiarFiltros = root.findViewById(R.id.btnLimpiarFiltros);
        tvResumenFiltros = root.findViewById(R.id.tvResumenFiltros);

        adapter = new AdaptadorCantos(listaCantos, getActivity());
        lista.setHasFixedSize(true);
        lista.setLayoutManager(new LinearLayoutManager(getActivity()));
        lista.setAdapter(adapter);

        FloatingActionButton fabNuevo = root.findViewById(R.id.fabTodosNuevoCanto);
        fabNuevo.setOnClickListener(v -> nuevoCanto());

        btnFiltroMomento.setOnClickListener(v -> abrirSelectorFiltro(FILTER_MOMENTO));
        btnFiltroTiempo.setOnClickListener(v -> abrirSelectorFiltro(FILTER_TIEMPO));
        btnLimpiarFiltros.setOnClickListener(v -> limpiarFiltrosLiturgicos());
        actualizarBotonesFiltro();

        cantosViewModel.getTodosCantos().observe(getViewLifecycleOwner(), cantos -> {
            listaCache.clear();
            if (cantos != null) {
                listaCache.addAll(cantos);
            }
            progressBar.setVisibility(View.GONE);
            if (containerSinInternet != null) containerSinInternet.setVisibility(View.GONE);

            if (pendingDialogType != FILTER_NONE) {
                int typeToOpen = pendingDialogType;
                pendingDialogType = FILTER_NONE;
                mostrarDialogoFiltro(typeToOpen);
            }
            filtrarYMostrar();
        });

        cantosViewModel.getErrorMessage().observe(getViewLifecycleOwner(), error -> {
            if (error != null && !error.isEmpty()) {
                pendingDialogType = FILTER_NONE;
                progressBar.setVisibility(View.GONE);
                if (containerSinInternet != null) containerSinInternet.setVisibility(View.VISIBLE);
            }
        });

        cantosViewModel.getIsLoading().observe(getViewLifecycleOwner(), isLoading -> {
            progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        });

        return root;
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.menu_lista_todos_cantos, menu);

        MenuItem item = menu.findItem(R.id.buscar);
        SearchView buscador = (SearchView) item.getActionView();
        if (buscador != null) {
            buscador.setOnQueryTextListener(oyente);
            buscador.setQueryHint(getString(R.string.buscar));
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

    private void abrirSelectorFiltro(int tipo) {
        if (!listaCache.isEmpty()) {
            mostrarDialogoFiltro(tipo);
            return;
        }

        if (!isNetworkAvailable()) {
            progressBar.setVisibility(View.GONE);
            if (containerSinInternet != null) containerSinInternet.setVisibility(View.VISIBLE);
            if (containerInstruccion != null) containerInstruccion.setVisibility(View.GONE);
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
            return;
        }

        if (containerSinInternet != null) containerSinInternet.setVisibility(View.GONE);
        pendingDialogType = tipo;
        cantosViewModel.loadAllCantos();
    }

    private void mostrarDialogoFiltro(int tipo) {
        if (!isAdded() || getContext() == null) return;

        // Agrupar valores únicos presentes en los cantos públicos (normalizados pero conservando etiqueta legible)
        Map<String, String> etiquetaPorClave = new LinkedHashMap<>();
        Map<String, Integer> conteoPorClave = new LinkedHashMap<>();

        for (Canto c : listaCache) {
            if (c == null) continue;
            List<String> valores = (tipo == FILTER_MOMENTO) ? c.getMomentos() : c.getTiempos();
            if (valores == null) continue;

            for (String raw : valores) {
                if (raw == null) continue;
                String trimmed = raw.trim();
                if (trimmed.isEmpty()) continue;

                String key = quitaDiacriticos(trimmed.toLowerCase());
                if (!etiquetaPorClave.containsKey(key)) {
                    etiquetaPorClave.put(key, trimmed);
                }
                Integer prev = conteoPorClave.get(key);
                conteoPorClave.put(key, (prev == null ? 0 : prev) + 1);
            }
        }

        // Ordenar alfabéticamente por su etiqueta visible
        TreeMap<String, String> ordenados = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, String> entry : etiquetaPorClave.entrySet()) {
            ordenados.put(entry.getValue(), entry.getKey());
        }

        String opcionTodos = (tipo == FILTER_MOMENTO) ? "Todos los momentos" : "Todos los tiempos";
        String[] opcionesDisplay = new String[ordenados.size() + 1];
        String[] opcionesValor = new String[ordenados.size() + 1];
        opcionesDisplay[0] = opcionTodos;
        opcionesValor[0] = null;

        String seleccionActual = (tipo == FILTER_MOMENTO) ? momentoSeleccionado : tiempoSeleccionado;
        String seleccionClave = seleccionActual != null
                ? quitaDiacriticos(seleccionActual.trim().toLowerCase())
                : null;
        int checkedItem = 0;

        int i = 1;
        for (Map.Entry<String, String> entry : ordenados.entrySet()) {
            String etiqueta = entry.getKey();
            String clave = entry.getValue();
            int count = conteoPorClave.containsKey(clave) ? conteoPorClave.get(clave) : 0;

            opcionesDisplay[i] = etiqueta + " (" + count + ")";
            opcionesValor[i] = etiqueta;
            if (seleccionClave != null && seleccionClave.equals(clave)) {
                checkedItem = i;
            }
            i++;
        }

        String titulo = (tipo == FILTER_MOMENTO) ? "Filtrar por Momento" : "Filtrar por Tiempo";
        new MaterialAlertDialogBuilder(requireContext(), R.style.CustomMaterialDialog)
                .setTitle(titulo)
                .setSingleChoiceItems(opcionesDisplay, checkedItem, (dialog, which) -> {
                    String elegido = opcionesValor[which];
                    if (tipo == FILTER_MOMENTO) {
                        momentoSeleccionado = elegido;
                    } else {
                        tiempoSeleccionado = elegido;
                    }
                    actualizarBotonesFiltro();
                    filtrarYMostrar();
                    dialog.dismiss();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void limpiarFiltrosLiturgicos() {
        momentoSeleccionado = null;
        tiempoSeleccionado = null;
        actualizarBotonesFiltro();
        filtrarYMostrar();
    }

    private void actualizarBotonesFiltro() {
        if (btnFiltroMomento != null) {
            btnFiltroMomento.setText(momentoSeleccionado != null ? "Momento: " + momentoSeleccionado : "Momento");
        }
        if (btnFiltroTiempo != null) {
            btnFiltroTiempo.setText(tiempoSeleccionado != null ? "Tiempo: " + tiempoSeleccionado : "Tiempo");
        }
        if (btnLimpiarFiltros != null) {
            boolean hasAny = (momentoSeleccionado != null) || (tiempoSeleccionado != null);
            btnLimpiarFiltros.setVisibility(hasAny ? View.VISIBLE : View.GONE);
        }
    }

    // Método para obtener los datos en memoria o descargarlos de Firebase cuando haga falta
    private void buscarEnFirebase(String texto) {
        ultimaBusqueda = texto != null ? texto : "";
        if (!isNetworkAvailable()) {
            progressBar.setVisibility(View.GONE);
            if (containerSinInternet != null) containerSinInternet.setVisibility(View.VISIBLE);
            if (containerInstruccion != null) containerInstruccion.setVisibility(View.GONE);
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
            if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
            listaCantos.clear();
            adapter.actualizarLista(listaCantos);
            return;
        }

        if (containerSinInternet != null) containerSinInternet.setVisibility(View.GONE);

        if (!listaCache.isEmpty()) {
            filtrarYMostrar();
            return;
        }

        cantosViewModel.loadAllCantos();
    }

    private void filtrarYMostrar() {
        String trimmed = ultimaBusqueda != null ? ultimaBusqueda.trim() : "";
        boolean hasLiturgicalFilter = (momentoSeleccionado != null) || (tiempoSeleccionado != null);
        boolean hasTextQuery = hasLiturgicalFilter ? !trimmed.isEmpty() : trimmed.length() >= 3;

        if (!hasLiturgicalFilter && !hasTextQuery) {
            listaCantos.clear();
            adapter.actualizarLista(listaCantos);
            if (containerInstruccion != null) containerInstruccion.setVisibility(View.VISIBLE);
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
            if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
            return;
        }

        listaCantos.clear();
        String q = quitaDiacriticos(trimmed.toLowerCase());
        String momentoKey = momentoSeleccionado != null ? quitaDiacriticos(momentoSeleccionado.trim().toLowerCase()) : null;
        String tiempoKey = tiempoSeleccionado != null ? quitaDiacriticos(tiempoSeleccionado.trim().toLowerCase()) : null;

        for (Canto z : listaCache) {
            if (z == null || z.getNombre() == null || z.getId() == null) continue;

            if (hasTextQuery) {
                String nombre = quitaDiacriticos(z.getNombre().toLowerCase());
                String autor = z.getAutor() != null ? quitaDiacriticos(z.getAutor().toLowerCase()) : "";
                if (!nombre.contains(q) && !autor.contains(q)) {
                    continue;
                }
            }

            if (momentoKey != null && !contieneValorNormalizado(z.getMomentos(), momentoKey)) {
                continue;
            }

            if (tiempoKey != null && !contieneValorNormalizado(z.getTiempos(), tiempoKey)) {
                continue;
            }

            listaCantos.add(z);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            listaCantos.sort((c1, c2) -> c1.getNombre().compareToIgnoreCase(c2.getNombre()));
        } else {
            Collections.sort(listaCantos, (c1, c2) -> c1.getNombre().compareToIgnoreCase(c2.getNombre()));
        }

        adapter.actualizarLista(listaCantos);
        lista.scrollToPosition(0);

        if (containerInstruccion != null) containerInstruccion.setVisibility(View.GONE);
        if (containerSinInternet != null) containerSinInternet.setVisibility(View.GONE);

        if (listaCantos.isEmpty()) {
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.VISIBLE);
            if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
        } else {
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
            if (tvResumenFiltros != null) {
                tvResumenFiltros.setVisibility(View.VISIBLE);
                tvResumenFiltros.setText(
                        listaCantos.size() == 1
                                ? "1 canto encontrado"
                                : listaCantos.size() + " cantos encontrados"
                );
            }
        }
    }

    private boolean contieneValorNormalizado(List<String> valores, String targetKey) {
        if (valores == null || valores.isEmpty()) return false;
        for (String val : valores) {
            if (val == null) continue;
            if (quitaDiacriticos(val.trim().toLowerCase()).equals(targetKey)) {
                return true;
            }
        }
        return false;
    }

    private boolean isNetworkAvailable() {
        Context ctx = getContext();
        if (ctx == null) return false;

        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network nw = cm.getActiveNetwork();
                if (nw == null) return false;
                NetworkCapabilities nc = cm.getNetworkCapabilities(nw);
                return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            } else {
                NetworkInfo ni = cm.getActiveNetworkInfo();
                return ni != null && ni.isConnected();
            }
        } catch (Exception e) {
            return true;
        }
    }

    private void nuevoCanto() {
        Activity activity = getActivity();

        Intent i = new Intent(activity, NuevoCantoActivity.class);
        i.putExtra("getTipo", 0);
        startActivity(i);

        assert activity != null;

        Transiciones.left(activity);
    }

    public static String quitaDiacriticos(String s) {
        if (s == null) return "";
        String normalized = Normalizer.normalize(s, Normalizer.Form.NFD);
        return DIACRITICS_PATTERN.matcher(normalized).replaceAll("");
    }

    SearchView.OnQueryTextListener oyente = new SearchView.OnQueryTextListener() {
        @Override
        public boolean onQueryTextSubmit(String query) {
            return false;
        }

        @Override
        public boolean onQueryTextChange(String s) {
            ultimaBusqueda = s != null ? s : "";
            boolean hasLiturgicalFilter = (momentoSeleccionado != null) || (tiempoSeleccionado != null);

            if (hasLiturgicalFilter) {
                if (!listaCache.isEmpty()) {
                    filtrarYMostrar();
                } else {
                    buscarEnFirebase(ultimaBusqueda);
                }
            } else if (ultimaBusqueda.trim().length() < 3) {
                filtrarYMostrar();
            } else {
                if (containerInstruccion != null) containerInstruccion.setVisibility(View.GONE);
                buscarEnFirebase(ultimaBusqueda);
            }

            return true;
        }
    };
}
