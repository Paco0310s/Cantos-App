package com.pacosotelo.coro.ui;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.modelos.Esquema;
import com.pacosotelo.coro.repository.GruposRepository;
import com.pacosotelo.coro.tools.CantoEsquemaEditAdapter;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.FechaHelper;
import com.pacosotelo.coro.tools.GrupoActivoManager;
import com.pacosotelo.coro.tools.SelectorCantoDialog;
import com.pacosotelo.coro.tools.Transiciones;
import com.pacosotelo.coro.viewmodel.EsquemasViewModel;
import com.pacosotelo.coro.viewmodel.GruposViewModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class NuevoEsquemaActivity extends AppCompatActivity {
    private Button bAgregarCanto, bGuardarEsquema;
    private EditText etNombreEsquema;
    private RecyclerView rvCantosEsquema;
    private final ArrayList<Canto> listaCantos = new ArrayList<>();
    private CantoEsquemaEditAdapter adapter2;
    private Esquema esquema;
    private EsquemasViewModel esquemasViewModel;
    private GruposViewModel gruposViewModel;
    private boolean esEdicion = false;
    private boolean esDuplicado = false;
    private boolean guardandoEsquema = false;
    private int indiceEditandoCanto = -1;
    private String nombreInicial = "";
    private List<String> cantosIdsIniciales = new ArrayList<>();

    private final ActivityResultLauncher<Intent> editarCantoLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                int idx = indiceEditandoCanto;
                indiceEditandoCanto = -1;
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                Canto actualizado;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    actualizado = result.getData().getSerializableExtra("canto", Canto.class);
                } else {
                    actualizado = (Canto) result.getData().getSerializableExtra("canto");
                }
                if (actualizado == null || idx < 0 || idx >= listaCantos.size()) return;
                listaCantos.set(idx, actualizado);
                if (esquema != null) {
                    esquema.setCantos(new ArrayList<>(listaCantos));
                }
                if (adapter2 != null) {
                    adapter2.notifyItemChanged(idx);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableForDarkToolbar(this);
        setContentView(R.layout.activity_nuevo_esquema);
        EdgeToEdgeHelper.applyToolbarInsets(this, R.id.appBarLayout, true);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackPress();
            }
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            esquema = getIntent().getSerializableExtra("esquema", Esquema.class);
        } else {
            esquema = (Esquema) getIntent().getSerializableExtra("esquema");
        }
        esEdicion = (esquema != null);
        esDuplicado = !esEdicion && getIntent().getBooleanExtra("esDuplicado", false);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        int tituloRes = esEdicion
                ? R.string.titulo_modificar_esquema
                : (esDuplicado ? R.string.titulo_duplicar_esquema : R.string.titulo_nuevo_esquema);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setTitle(getString(tituloRes));
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        TextView tvHeaderEsquema = findViewById(R.id.tvHeaderEsquema);
        if (tvHeaderEsquema != null) {
            tvHeaderEsquema.setText(tituloRes);
        }

        bAgregarCanto = findViewById(R.id.bAgregarCanto);
        bGuardarEsquema = findViewById(R.id.bGuardarEsquema);
        if (esEdicion && bGuardarEsquema != null) {
            bGuardarEsquema.setText(R.string.modificar);
        }

        etNombreEsquema = findViewById(R.id.etNombreEsquema);
        rvCantosEsquema = findViewById(R.id.rvCantosEsquema);
        rvCantosEsquema.setLayoutManager(new LinearLayoutManager(this));

        cargarEstadoInicialDesdeIntent();
        capturarEstadoInicial();

        esquemasViewModel = new ViewModelProvider(this).get(EsquemasViewModel.class);
        gruposViewModel = new ViewModelProvider(this).get(GruposViewModel.class);

        esquemasViewModel.getSaveSuccess().observe(this, isSuccess -> {
            if (Boolean.TRUE.equals(isSuccess)) {
                int msgRes = esEdicion
                        ? R.string.msg_esquema_modificado
                        : (esDuplicado ? R.string.msg_esquema_duplicado : R.string.msg_esquema_agregado);
                Toast.makeText(this, getString(msgRes), Toast.LENGTH_SHORT).show();
                regresar();
            }
        });

        esquemasViewModel.getDeleteSuccess().observe(this, isSuccess -> {
            if (Boolean.TRUE.equals(isSuccess)) {
                Toast.makeText(this, getString(R.string.msg_esquema_eliminado), Toast.LENGTH_SHORT).show();
                regresar();
            }
        });

        esquemasViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                esquemasViewModel.clearErrorMessage();
            }
        });

        bAgregarCanto.setOnClickListener(v -> agregarCanto());
        bGuardarEsquema.setOnClickListener(v -> guardarEsquema());

        adapter2 = new CantoEsquemaEditAdapter(listaCantos, (view, position) -> {
            if (position < 0 || position >= listaCantos.size()) return;
            if (esEdicion) {
                indiceEditandoCanto = position;
                Intent intent = new Intent(this, NuevoCantoActivity.class);
                intent.putExtra("tipo", 1);
                intent.putExtra("canto", listaCantos.get(position));
                intent.putExtra("retornarResultado", true);
                editarCantoLauncher.launch(intent);
            } else {
                Intent i = new Intent(this, CantoActivity.class);
                i.putExtra("canto", listaCantos.get(position));
                startActivity(i);
            }
            Transiciones.left(this);
        });
        rvCantosEsquema.setAdapter(adapter2);

        ItemTouchHelper.SimpleCallback simpleCallback = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN,
                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT
        ) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                int fromPosition = viewHolder.getBindingAdapterPosition();
                int toPosition = target.getBindingAdapterPosition();

                if (fromPosition != RecyclerView.NO_POSITION && toPosition != RecyclerView.NO_POSITION) {
                    Collections.swap(listaCantos, fromPosition, toPosition);
                    if (esquema != null) esquema.setCantos(new ArrayList<>(listaCantos));
                    adapter2.notifyItemMoved(fromPosition, toPosition);
                    return true;
                }
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION && position < listaCantos.size()) {
                    Canto cantoEliminado = listaCantos.remove(position);
                    if (esquema != null) esquema.setCantos(new ArrayList<>(listaCantos));
                    adapter2.notifyItemRemoved(position);
                    adapter2.notifyItemRangeChanged(position, listaCantos.size());
                    String nombre = cantoEliminado != null && cantoEliminado.getNombre() != null
                            ? cantoEliminado.getNombre()
                            : "Canto";
                    Toast.makeText(NuevoEsquemaActivity.this, nombre + " removido", Toast.LENGTH_SHORT).show();
                }
            }
        };

        new ItemTouchHelper(simpleCallback).attachToRecyclerView(rvCantosEsquema);
    }

    private void cargarEstadoInicialDesdeIntent() {
        if (esEdicion && esquema != null) {
            if (etNombreEsquema != null) {
                etNombreEsquema.setText(esquema.getNombre() != null ? esquema.getNombre() : "");
            }
            if (esquema.getCantos() != null) {
                listaCantos.clear();
                listaCantos.addAll(esquema.getCantos());
            }
        } else if (esDuplicado) {
            String nombre = getIntent().getStringExtra("nombreInicial");
            if (etNombreEsquema != null && nombre != null) {
                etNombreEsquema.setText(nombre);
                etNombreEsquema.setSelection(nombre.length());
            }
            Object rawCantos = getIntent().getSerializableExtra("listaCantosInicial");
            if (rawCantos instanceof ArrayList<?>) {
                for (Object obj : (ArrayList<?>) rawCantos) {
                    if (obj instanceof Canto) {
                        listaCantos.add((Canto) obj);
                    }
                }
            }
        }
    }

    private void capturarEstadoInicial() {
        nombreInicial = (etNombreEsquema != null && etNombreEsquema.getText() != null)
                ? etNombreEsquema.getText().toString()
                : "";
        cantosIdsIniciales = extraerCantosIds();
    }

    private List<String> extraerCantosIds() {
        List<String> ids = new ArrayList<>();
        for (Canto c : listaCantos) {
            if (c != null && c.getId() != null) {
                ids.add(c.getId());
            }
        }
        return ids;
    }

    private boolean tieneCambiosSinGuardar() {
        String nombreActual = (etNombreEsquema != null && etNombreEsquema.getText() != null)
                ? etNombreEsquema.getText().toString()
                : "";
        return !nombreActual.equals(nombreInicial) || !extraerCantosIds().equals(cantosIdsIniciales);
    }

    private void handleBackPress() {
        if (tieneCambiosSinGuardar()) {
            new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                    .setTitle("¿Descartar cambios?")
                    .setMessage("Tienes cambios sin guardar. Si sales ahora se perderán.")
                    .setPositiveButton("Descartar", (d, w) -> regresar())
                    .setNegativeButton("Seguir editando", null)
                    .show();
            return;
        }
        regresar();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (esEdicion) {
            getMenuInflater().inflate(R.menu.menu_esquema, menu);
            return true;
        }
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (!esEdicion) {
            return super.onOptionsItemSelected(item);
        }
        if (item.getItemId() == R.id.duplicarEsquema) {
            duplicarEsquema();
            return true;
        }
        if (item.getItemId() == R.id.eliminar) {
            solicitarEliminarEsquema();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void duplicarEsquema() {
        String nombreBase = (etNombreEsquema != null && etNombreEsquema.getText() != null)
                ? etNombreEsquema.getText().toString().trim()
                : "";
        if (nombreBase.isEmpty() && esquema != null && esquema.getNombre() != null) {
            nombreBase = esquema.getNombre().trim();
        }
        String nombreCopia = nombreBase.isEmpty() ? "" : nombreBase + " (Copia)";

        Intent i = new Intent(this, NuevoEsquemaActivity.class);
        i.putExtra("esDuplicado", true);
        i.putExtra("nombreInicial", nombreCopia);
        i.putExtra("listaCantosInicial", new ArrayList<>(listaCantos));
        startActivity(i);
        Transiciones.left(this);
    }

    private void solicitarEliminarEsquema() {
        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
        if (usuario == null) {
            Toast.makeText(this, getString(R.string.msg_no_usuario), Toast.LENGTH_SHORT).show();
            return;
        }

        String grupoId = esquema != null && esquema.getGrupo_id() != null && !esquema.getGrupo_id().trim().isEmpty()
                ? esquema.getGrupo_id().trim()
                : GrupoActivoManager.getCached(this);
        if (grupoId.isEmpty()) {
            Toast.makeText(this, "Error al identificar el grupo del esquema", Toast.LENGTH_SHORT).show();
            return;
        }

        gruposViewModel.verificarEsAdmin(grupoId, usuario.getUid(), new GruposRepository.AdminCheckCallback() {
            @Override
            public void onResult(boolean esAdmin) {
                if (isFinishing() || isDestroyed()) return;
                if (esAdmin) {
                    mostrarConfirmacionEliminarEsquema();
                } else {
                    Toast.makeText(NuevoEsquemaActivity.this, getString(R.string.msg_no_permisos), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(NuevoEsquemaActivity.this, message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void mostrarConfirmacionEliminarEsquema() {
        new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                .setTitle("Eliminar esquema")
                .setMessage(getString(R.string.msg_eliminar_esquema))
                .setPositiveButton(getString(R.string.eliminar), (dialog, which) -> {
                    if (esquema == null) return;
                    if (esquema.getGrupo_id() == null || esquema.getGrupo_id().trim().isEmpty()) {
                        esquema.setGrupo_id(GrupoActivoManager.getCached(this));
                    }
                    FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
                    esquemasViewModel.deleteEsquema(esquema, usuario != null ? usuario.getUid() : "");
                })
                .setNegativeButton(getString(R.string.cancelar), (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void agregarCanto() {
        GrupoActivoManager.resolveGrupoActivo(this, resolvedGrupo -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (resolvedGrupo.isEmpty()) {
                Toast.makeText(this, getString(R.string.msg_grupo_necesario_esquema), Toast.LENGTH_SHORT).show();
                return;
            }
            SelectorCantoDialog.mostrar(this, resolvedGrupo, esquemasViewModel, canto -> {
                listaCantos.add(canto);
                if (esquema != null) esquema.setCantos(new ArrayList<>(listaCantos));
                if (adapter2 != null) {
                    adapter2.notifyItemInserted(listaCantos.size() - 1);
                }
            });
        });
    }

    private void guardarEsquema() {
        if (guardandoEsquema) {
            return;
        }

        String nombre = (etNombreEsquema != null && etNombreEsquema.getText() != null)
                ? etNombreEsquema.getText().toString().trim()
                : "";
        if (nombre.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_ingresa_nombre_esquema), Toast.LENGTH_SHORT).show();
            return;
        }

        if (listaCantos.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_agrega_un_canto), Toast.LENGTH_SHORT).show();
            return;
        }

        guardandoEsquema = true;
        if (bGuardarEsquema != null) bGuardarEsquema.setEnabled(false);

        GrupoActivoManager.resolveGrupoActivo(this, resolvedGrupo -> {
            guardandoEsquema = false;
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (bGuardarEsquema != null) bGuardarEsquema.setEnabled(true);

            if (resolvedGrupo.isEmpty()) {
                Toast.makeText(this, getString(R.string.msg_grupo_necesario_esquema), Toast.LENGTH_SHORT).show();
                return;
            }
            ejecutarGuardarEsquema(resolvedGrupo, nombre);
        });
    }

    private void ejecutarGuardarEsquema(@NonNull String grupoId, @NonNull String nombre) {
        if (esEdicion && (esquema == null || esquema.getGrupo_id() == null || !esquema.getGrupo_id().equals(grupoId))) {
            Toast.makeText(this, getString(R.string.msg_no_modificar_esquema), Toast.LENGTH_SHORT).show();
            return;
        }

        Esquema esquemaMod = new Esquema();
        esquemaMod.setGrupo_id(grupoId);
        esquemaMod.setNombre(nombre);
        esquemaMod.setCantosIds(extraerCantosIds());

        String fechaIso = FechaHelper.ahoraIso();
        if (esEdicion) {
            esquemaMod.setId(esquema.getId());
            esquemaMod.setApp(esquema.getApp() != null ? esquema.getApp() : "");
            esquemaMod.setFecha_creacion(esquema.getFecha_creacion());
            esquemaMod.setFecha_modificacion(fechaIso);
        } else {
            esquemaMod.setId(UUID.randomUUID().toString());
            esquemaMod.setApp("");
            esquemaMod.setFecha_creacion(fechaIso);
        }

        esquemasViewModel.saveEsquema(esquemaMod);
    }

    @Override
    public boolean onSupportNavigateUp() {
        handleBackPress();
        return false;
    }

    private void regresar() {
        finish();
        Transiciones.right(this);
    }
}
