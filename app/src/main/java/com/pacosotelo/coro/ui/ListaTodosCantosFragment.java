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
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SearchView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.facebook.shimmer.ShimmerFrameLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.tools.AdaptadorCantos;
import com.pacosotelo.coro.tools.CantosPublicosClient;
import com.pacosotelo.coro.tools.FavoritosManager;
import com.pacosotelo.coro.tools.MenuHelper;
import com.pacosotelo.coro.tools.Transiciones;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class ListaTodosCantosFragment extends Fragment {
    private static final int FILTER_NONE = 0;
    private static final int FILTER_MOMENTO = 1;
    private static final int FILTER_TIEMPO = 2;
    private static final long SEARCH_DEBOUNCE_MS = 350L;
    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("[\\p{InCombiningDiacriticalMarks}]");

    private final List<Canto> listaCantos = new ArrayList<>();
    private final List<CantosPublicosClient.FiltroOpcion> filtrosMomentos = new ArrayList<>();
    private final List<CantosPublicosClient.FiltroOpcion> filtrosTiempos = new ArrayList<>();
    private final Handler searchHandler = new Handler(Looper.getMainLooper());

    private RecyclerView lista;
    private AdaptadorCantos adapter;
    private ShimmerFrameLayout shimmerTodosCantos;
    private View containerSinInternet;
    private View containerInstruccion;
    private View containerSinResultados;
    private MaterialButton btnFiltroMomento;
    private MaterialButton btnFiltroTiempo;
    private MaterialButton btnLimpiarFiltros;
    private TextView tvResumenFiltros;

    private String ultimaBusqueda = "";
    private String momentoSeleccionado = null;
    private String tiempoSeleccionado = null;
    private boolean filtrosCargados = false;
    private int pendingDialogType = FILTER_NONE;
    private int currentSearchRequestId = 0;
    private Runnable pendingSearchRunnable;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_lista_todos_cantos, container, false);

        lista = root.findViewById(R.id.listaTodosCantos);
        shimmerTodosCantos = root.findViewById(R.id.shimmerTodosCantos);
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

        return root;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mostrarCargando(false);
        if (pendingSearchRunnable != null) {
            searchHandler.removeCallbacks(pendingSearchRunnable);
            pendingSearchRunnable = null;
        }
        currentSearchRequestId++;
        pendingDialogType = FILTER_NONE;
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
        if (filtrosCargados) {
            mostrarDialogoFiltro(tipo);
            return;
        }

        if (!isNetworkAvailable()) {
            mostrarEstadoSinInternet();
            return;
        }

        mostrarCargando(true);
        pendingDialogType = tipo;

        CantosPublicosClient.obtenerFiltros(new CantosPublicosClient.Callback<CantosPublicosClient.FiltrosResult>() {
            @Override
            public void onSuccess(CantosPublicosClient.FiltrosResult result) {
                if (!isAdded() || getContext() == null) return;
                mostrarCargando(false);

                filtrosMomentos.clear();
                filtrosMomentos.addAll(result.momentos);
                filtrosTiempos.clear();
                filtrosTiempos.addAll(result.tiempos);
                filtrosCargados = true;

                boolean hasLiturgicalFilter = (momentoSeleccionado != null) || (tiempoSeleccionado != null);
                String trimmed = ultimaBusqueda != null ? ultimaBusqueda.trim() : "";
                if (listaCantos.isEmpty() && !hasLiturgicalFilter && trimmed.length() < 3 && containerInstruccion != null) {
                    containerInstruccion.setVisibility(View.VISIBLE);
                }

                int typeToOpen = pendingDialogType;
                pendingDialogType = FILTER_NONE;
                if (typeToOpen != FILTER_NONE) {
                    mostrarDialogoFiltro(typeToOpen);
                }
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                pendingDialogType = FILTER_NONE;
                mostrarEstadoSinInternet();
            }
        });
    }

    private void mostrarDialogoFiltro(int tipo) {
        if (!isAdded() || getContext() == null) return;

        List<CantosPublicosClient.FiltroOpcion> opciones = (tipo == FILTER_MOMENTO)
                ? filtrosMomentos
                : filtrosTiempos;

        String opcionTodos = (tipo == FILTER_MOMENTO) ? "Todos los momentos" : "Todos los tiempos";
        String[] opcionesDisplay = new String[opciones.size() + 1];
        String[] opcionesValor = new String[opciones.size() + 1];
        opcionesDisplay[0] = opcionTodos;
        opcionesValor[0] = null;

        String seleccionActual = (tipo == FILTER_MOMENTO) ? momentoSeleccionado : tiempoSeleccionado;
        String seleccionClave = seleccionActual != null
                ? quitaDiacriticos(seleccionActual.trim().toLowerCase())
                : null;
        int checkedItem = 0;

        for (int i = 0; i < opciones.size(); i++) {
            CantosPublicosClient.FiltroOpcion opcion = opciones.get(i);
            opcionesDisplay[i + 1] = opcion.valor + " (" + opcion.conteo + ")";
            opcionesValor[i + 1] = opcion.valor;
            if (seleccionClave != null
                    && seleccionClave.equals(quitaDiacriticos(opcion.valor.trim().toLowerCase()))) {
                checkedItem = i + 1;
            }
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
                    dialog.dismiss();

                    boolean hasLiturgicalFilter = (momentoSeleccionado != null) || (tiempoSeleccionado != null);
                    String trimmed = ultimaBusqueda != null ? ultimaBusqueda.trim() : "";
                    if (!hasLiturgicalFilter && trimmed.length() < 3) {
                        mostrarEstadoInstruccion();
                    } else {
                        ejecutarBusquedaServidor();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void limpiarFiltrosLiturgicos() {
        momentoSeleccionado = null;
        tiempoSeleccionado = null;
        actualizarBotonesFiltro();

        String trimmed = ultimaBusqueda != null ? ultimaBusqueda.trim() : "";
        if (trimmed.length() >= 3) {
            ejecutarBusquedaServidor();
        } else {
            mostrarEstadoInstruccion();
        }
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

    private void ejecutarBusquedaServidor() {
        String trimmed = ultimaBusqueda != null ? ultimaBusqueda.trim() : "";
        boolean hasLiturgicalFilter = (momentoSeleccionado != null) || (tiempoSeleccionado != null);
        if (!hasLiturgicalFilter && trimmed.length() < 3) {
            mostrarEstadoInstruccion();
            return;
        }

        if (!isNetworkAvailable()) {
            mostrarEstadoSinInternet();
            return;
        }

        final int reqId = ++currentSearchRequestId;
        mostrarCargando(true);

        String queryParam = trimmed.isEmpty() ? null : trimmed;
        CantosPublicosClient.buscar(queryParam, momentoSeleccionado, tiempoSeleccionado,
                new CantosPublicosClient.Callback<CantosPublicosClient.BusquedaResult>() {
                    @Override
                    public void onSuccess(CantosPublicosClient.BusquedaResult result) {
                        if (!isAdded() || reqId != currentSearchRequestId) return;

                        mostrarCargando(false);
                        if (containerSinInternet != null) containerSinInternet.setVisibility(View.GONE);
                        if (containerInstruccion != null) containerInstruccion.setVisibility(View.GONE);

                        listaCantos.clear();
                        if (result != null && result.items != null) {
                            listaCantos.addAll(result.items);
                        }
                        adapter.actualizarLista(listaCantos);
                        lista.scrollToPosition(0);

                        if (listaCantos.isEmpty()) {
                            if (containerSinResultados != null) containerSinResultados.setVisibility(View.VISIBLE);
                            if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
                        } else {
                            if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
                            if (tvResumenFiltros != null) {
                                tvResumenFiltros.setVisibility(View.VISIBLE);
                                if (result != null && result.total > listaCantos.size()) {
                                    tvResumenFiltros.setText(
                                            "Mostrando " + listaCantos.size() + " de " + result.total + " cantos (refina tu búsqueda)"
                                    );
                                } else {
                                    tvResumenFiltros.setText(
                                            listaCantos.size() == 1
                                                    ? "1 canto encontrado"
                                                    : listaCantos.size() + " cantos encontrados"
                                    );
                                }
                            }
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded() || reqId != currentSearchRequestId) return;
                        mostrarEstadoSinInternet();
                    }
                });
    }

    private void mostrarCargando(boolean cargando) {
        if (shimmerTodosCantos == null) return;
        if (cargando) {
            shimmerTodosCantos.setVisibility(View.VISIBLE);
            shimmerTodosCantos.startShimmer();
            if (lista != null) lista.setVisibility(View.INVISIBLE);
            if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
            if (containerInstruccion != null) containerInstruccion.setVisibility(View.GONE);
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
            if (containerSinInternet != null) containerSinInternet.setVisibility(View.GONE);
        } else {
            shimmerTodosCantos.stopShimmer();
            shimmerTodosCantos.setVisibility(View.GONE);
            if (lista != null) lista.setVisibility(View.VISIBLE);
        }
    }

    private void mostrarEstadoInstruccion() {
        currentSearchRequestId++;
        mostrarCargando(false);
        listaCantos.clear();
        if (adapter != null) adapter.actualizarLista(listaCantos);
        if (containerInstruccion != null) containerInstruccion.setVisibility(View.VISIBLE);
        if (containerSinInternet != null) containerSinInternet.setVisibility(View.GONE);
        if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
        if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
    }

    private void mostrarEstadoSinInternet() {
        currentSearchRequestId++;
        mostrarCargando(false);
        listaCantos.clear();
        if (adapter != null) adapter.actualizarLista(listaCantos);
        if (containerSinInternet != null) containerSinInternet.setVisibility(View.VISIBLE);
        if (containerInstruccion != null) containerInstruccion.setVisibility(View.GONE);
        if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
        if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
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
        if (activity == null) return;

        Intent i = new Intent(activity, NuevoCantoActivity.class);
        i.putExtra("getTipo", 0);
        startActivity(i);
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
            ultimaBusqueda = query != null ? query : "";
            if (pendingSearchRunnable != null) {
                searchHandler.removeCallbacks(pendingSearchRunnable);
                pendingSearchRunnable = null;
            }
            ejecutarBusquedaServidor();
            return true;
        }

        @Override
        public boolean onQueryTextChange(String s) {
            ultimaBusqueda = s != null ? s : "";
            if (pendingSearchRunnable != null) {
                searchHandler.removeCallbacks(pendingSearchRunnable);
                pendingSearchRunnable = null;
            }

            boolean hasLiturgicalFilter = (momentoSeleccionado != null) || (tiempoSeleccionado != null);
            String trimmed = ultimaBusqueda.trim();

            if (!hasLiturgicalFilter && trimmed.length() < 3) {
                mostrarEstadoInstruccion();
                return true;
            }

            pendingSearchRunnable = () -> ejecutarBusquedaServidor();
            searchHandler.postDelayed(pendingSearchRunnable, SEARCH_DEBOUNCE_MS);
            return true;
        }
    };
}
