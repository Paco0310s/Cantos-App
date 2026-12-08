package com.pacosotelo.coro.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SearchView;

import com.facebook.shimmer.ShimmerFrameLayout;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.modelos.Grupo;
import com.pacosotelo.coro.modelos.Usuario;
import com.pacosotelo.coro.tools.AdaptadorCantos;
import com.pacosotelo.coro.tools.Constantes;
import com.pacosotelo.coro.tools.MenuHelper;
import com.pacosotelo.coro.tools.Transiciones;
import com.pacosotelo.coro.viewmodel.CantosViewModel;
import com.pacosotelo.coro.viewmodel.GruposViewModel;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.TreeMap;
import java.util.regex.Pattern;

public class ListaCantosFragment extends Fragment {
    private static final int FILTER_MOMENTO = 1;
    private static final int FILTER_TIEMPO = 2;
    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("[\\p{InCombiningDiacriticalMarks}]");

    private List<Canto> listaCantos;
    private List<Canto> listaRespaldo;
    private RecyclerView lista;
    private AdaptadorCantos adapter;
    private ShimmerFrameLayout shimmerCantos;
    private FloatingActionButton fabNuevo;
    private View noGroupContainer;
    private View containerFiltros;
    private View containerSinResultados;
    private MaterialButton btnFiltroMomento;
    private MaterialButton btnFiltroTiempo;
    private MaterialButton btnLimpiarFiltros;
    private TextView tvResumenFiltros;
    private Button btnCrearGrupo, btnUnirseGrupo, btnRepertorioRapido;
    private TextView tvNoGroup;

    private String textoBusqueda = "";
    private String momentoSeleccionado = null;
    private String tiempoSeleccionado = null;
    private String ultimoGrupoId = null;

    private CantosViewModel cantosViewModel;
    private GruposViewModel gruposViewModel;
    private boolean accionPendienteNuevoCanto = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (Constantes.GRUPO_SELECCIONADO == null || Constantes.GRUPO_SELECCIONADO.trim().isEmpty()) {
            inicializarFirebase();
        } else {
            cargarCantos();
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_lista_cantos, container, false);

        cantosViewModel = new ViewModelProvider(requireActivity()).get(CantosViewModel.class);
        gruposViewModel = new ViewModelProvider(requireActivity()).get(GruposViewModel.class);

        gruposViewModel.getGroupCreatedMessage().observe(getViewLifecycleOwner(), mensaje -> {
            if (mensaje != null && !mensaje.isEmpty()) {
                Toast.makeText(getActivity(), mensaje, Toast.LENGTH_LONG).show();
                gruposViewModel.clearGroupCreatedMessage();
            }
        });

        gruposViewModel.getErrorMessage().observe(getViewLifecycleOwner(), error -> {
            if (error != null && !error.isEmpty()) {
                accionPendienteNuevoCanto = false;
                if (btnRepertorioRapido != null) btnRepertorioRapido.setEnabled(true);
            }
        });

        gruposViewModel.getGroupOperationSuccess().observe(getViewLifecycleOwner(), success -> {
            if (Boolean.TRUE.equals(success)
                    && accionPendienteNuevoCanto
                    && Constantes.GRUPO_SELECCIONADO != null
                    && !Constantes.GRUPO_SELECCIONADO.trim().isEmpty()) {
                accionPendienteNuevoCanto = false;
                gruposViewModel.clearGroupOperationSuccess();
                nuevoCanto();
            }
        });

        lista = root.findViewById(R.id.lista);
        shimmerCantos = root.findViewById(R.id.shimmerCantos);
        containerFiltros = root.findViewById(R.id.containerFiltrosMisCantos);
        containerSinResultados = root.findViewById(R.id.containerSinResultados);
        btnFiltroMomento = root.findViewById(R.id.btnFiltroMomento);
        btnFiltroTiempo = root.findViewById(R.id.btnFiltroTiempo);
        btnLimpiarFiltros = root.findViewById(R.id.btnLimpiarFiltros);
        tvResumenFiltros = root.findViewById(R.id.tvResumenFiltros);

        btnFiltroMomento.setOnClickListener(v -> mostrarDialogoFiltro(FILTER_MOMENTO));
        btnFiltroTiempo.setOnClickListener(v -> mostrarDialogoFiltro(FILTER_TIEMPO));
        btnLimpiarFiltros.setOnClickListener(v -> limpiarFiltrosLiturgicos());
        actualizarBotonesFiltro();

        this.fabNuevo = root.findViewById(R.id.fabNuevoCanto);
        this.fabNuevo.setOnClickListener(v -> {
            if (Constantes.GRUPO_SELECCIONADO == null || Constantes.GRUPO_SELECCIONADO.trim().isEmpty()) {
                accionPendienteNuevoCanto = true;
                MenuHelper.mostrarDialogoRequiereGrupo(requireActivity(), gruposViewModel, () -> accionPendienteNuevoCanto = false);
                return;
            }
            nuevoCanto();
        });

        noGroupContainer = root.findViewById(R.id.no_group_container);
        tvNoGroup = root.findViewById(R.id.tvNoGroup);
        btnCrearGrupo = root.findViewById(R.id.btnCrearGrupo);
        btnUnirseGrupo = root.findViewById(R.id.btnUnirseGrupo);
        btnRepertorioRapido = root.findViewById(R.id.btnRepertorioRapido);

        btnCrearGrupo.setOnClickListener(v -> MenuHelper.mostrarDialogoCrearGrupo(requireActivity(), gruposViewModel));
        btnUnirseGrupo.setOnClickListener(v -> MenuHelper.mostrarDialogoUnirseGrupo(requireActivity(), gruposViewModel));
        btnRepertorioRapido.setOnClickListener(v -> {
            v.setEnabled(false);
            MenuHelper.crearGrupoRepertorioRapido(requireActivity(), gruposViewModel);
        });

        // Observar estado de carga
        cantosViewModel.getIsLoading().observe(getViewLifecycleOwner(), isLoading -> {
            if (isLoading) {
                shimmerCantos.setVisibility(View.VISIBLE);
                shimmerCantos.startShimmer();
            } else {
                shimmerCantos.stopShimmer();
                shimmerCantos.setVisibility(View.GONE);
            }
        });

        // Observar errores
        cantosViewModel.getErrorMessage().observe(getViewLifecycleOwner(), error -> {
            if (error != null && !error.isEmpty()) {
                Toast.makeText(getActivity(), error, Toast.LENGTH_SHORT).show();
            }
        });

        // Observar los cantos para la lista
        cantosViewModel.getCantos().observe(getViewLifecycleOwner(), cantos -> {
            listaRespaldo.clear();
            if (cantos != null) {
                listaRespaldo.addAll(cantos);
            }
            filtrarYMostrar();
        });

        // Configuración inicial del RecyclerView y Adaptador
        listaCantos = new ArrayList<>();
        listaRespaldo = new ArrayList<>();
        adapter = new AdaptadorCantos(listaCantos, getActivity());
        lista.setHasFixedSize(true);
        lista.setLayoutManager(new LinearLayoutManager(getActivity()));
        lista.setAdapter(adapter);

        gruposViewModel.getUsuarioLiveData().observe(getViewLifecycleOwner(), u -> {
            if (u != null) {
                Constantes.usuario = u;
                if (u.getGrupos() == null || u.getGrupos().isEmpty() || u.getGrupoActual() == null || u.getGrupoActual().isEmpty()) {
                    if (noGroupContainer != null) noGroupContainer.setVisibility(View.VISIBLE);
                    if (btnRepertorioRapido != null) btnRepertorioRapido.setEnabled(true);
                    if (containerFiltros != null) containerFiltros.setVisibility(View.GONE);
                    if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
                    if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
                    if (lista != null) lista.setVisibility(View.GONE);
                    if (fabNuevo != null) fabNuevo.setVisibility(View.INVISIBLE);
                    if (shimmerCantos != null) {
                        shimmerCantos.stopShimmer();
                        shimmerCantos.setVisibility(View.GONE);
                    }
                    Constantes.GRUPO_SELECCIONADO = null;
                } else {
                    if (noGroupContainer != null) noGroupContainer.setVisibility(View.GONE);
                    if (containerFiltros != null) containerFiltros.setVisibility(View.VISIBLE);
                    if (lista != null) lista.setVisibility(View.VISIBLE);
                    if (fabNuevo != null) fabNuevo.setVisibility(View.VISIBLE);
                    if (ultimoGrupoId != null && !ultimoGrupoId.equals(u.getGrupoActual())) {
                        momentoSeleccionado = null;
                        tiempoSeleccionado = null;
                        actualizarBotonesFiltro();
                    }
                    ultimoGrupoId = u.getGrupoActual();
                    Constantes.GRUPO_SELECCIONADO = u.getGrupoActual();
                    cargarCantos();
                }
            }
        });

        inicializarFirebase();

        return root;
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater){
        inflater.inflate(R.menu.menu_lista_todos_cantos, menu);

        MenuItem item = menu.findItem(R.id.buscar);

        SearchView buscador = (SearchView) item.getActionView();
        if (buscador != null) {
            buscador.setOnQueryTextListener(oyente);
            buscador.setQueryHint(getString(R.string.buscar));
        }

        super.onCreateOptionsMenu(menu, inflater);
    }

    @SuppressLint("NonConstantResourceId")
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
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

    private void inicializarFirebase() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            if (shimmerCantos != null) {
                shimmerCantos.stopShimmer();
                shimmerCantos.setVisibility(View.GONE);
            }
            return;
        }

        gruposViewModel.startListeningUsuario(currentUser.getUid());
    }

    private void cargarCantos() {
        if (Constantes.GRUPO_SELECCIONADO == null) {
            return;
        }

        final String grupoSeleccionado = Constantes.GRUPO_SELECCIONADO.trim();
        cantosViewModel.loadCantosByGrupo(grupoSeleccionado);
    }

    private void nuevoCanto() {
        Activity activity = getActivity();
        if (activity != null) {
            Intent i = new Intent(activity, NuevoCantoActivity.class);
            i.putExtra("getTipo", 0);
            startActivity(i);
            Transiciones.left(activity);
        }
    }

    public static String quitaDiacriticos(String s) {
        if (s == null) return "";
        String normalized = Normalizer.normalize(s, Normalizer.Form.NFD);
        return DIACRITICS_PATTERN.matcher(normalized).replaceAll("");
    }

    private void mostrarDialogoFiltro(int tipo) {
        if (!isAdded() || getContext() == null) return;

        Map<String, String> etiquetaPorClave = new LinkedHashMap<>();
        Map<String, Integer> conteoPorClave = new LinkedHashMap<>();

        for (Canto c : listaRespaldo) {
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

        if (etiquetaPorClave.isEmpty()) {
            Toast.makeText(
                    getActivity(),
                    tipo == FILTER_MOMENTO
                            ? "No hay cantos con momentos asignados en este grupo"
                            : "No hay cantos con tiempos asignados en este grupo",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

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

    private void filtrarYMostrar() {
        String trimmed = textoBusqueda != null ? textoBusqueda.trim() : "";
        boolean hasTextQuery = !trimmed.isEmpty();
        boolean hasLiturgicalFilter = (momentoSeleccionado != null) || (tiempoSeleccionado != null);
        boolean hasAnyFilter = hasTextQuery || hasLiturgicalFilter;

        String q = quitaDiacriticos(trimmed.toLowerCase());
        String momentoKey = momentoSeleccionado != null ? quitaDiacriticos(momentoSeleccionado.trim().toLowerCase()) : null;
        String tiempoKey = tiempoSeleccionado != null ? quitaDiacriticos(tiempoSeleccionado.trim().toLowerCase()) : null;

        List<Canto> listaFiltrada = new ArrayList<>();
        for (Canto z : listaRespaldo) {
            if (z == null || z.getNombre() == null) continue;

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

            listaFiltrada.add(z);
        }

        if (adapter != null) {
            adapter.actualizarLista(listaFiltrada);
        }

        boolean sinGrupoVisible = noGroupContainer != null && noGroupContainer.getVisibility() == View.VISIBLE;
        if (sinGrupoVisible) {
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
            if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
            return;
        }

        if (hasAnyFilter && listaFiltrada.isEmpty()) {
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.VISIBLE);
            if (tvResumenFiltros != null) tvResumenFiltros.setVisibility(View.GONE);
        } else {
            if (containerSinResultados != null) containerSinResultados.setVisibility(View.GONE);
            if (tvResumenFiltros != null) {
                if (hasAnyFilter) {
                    tvResumenFiltros.setVisibility(View.VISIBLE);
                    tvResumenFiltros.setText(
                            listaFiltrada.size() == 1
                                    ? "1 canto encontrado"
                                    : listaFiltrada.size() + " cantos encontrados"
                    );
                } else {
                    tvResumenFiltros.setVisibility(View.GONE);
                }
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

    // Buscador optimizado: No recrea el Adaptador en cada tecla presionada
    private final SearchView.OnQueryTextListener oyente = new SearchView.OnQueryTextListener() {
        @Override
        public boolean onQueryTextSubmit(String query) {
            return false;
        }

        @Override
        public boolean onQueryTextChange(String s) {
            textoBusqueda = s != null ? s : "";
            filtrarYMostrar();
            return true;
        }
    };
}
