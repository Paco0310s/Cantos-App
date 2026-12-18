package com.pacosotelo.coro.ui;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Grupo;
import com.pacosotelo.coro.modelos.Usuario;
import com.pacosotelo.coro.tools.AdaptadorMiembros;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.NotificacionesHelper;
import com.pacosotelo.coro.tools.Transiciones;
import com.pacosotelo.coro.viewmodel.MiembrosViewModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MiembrosGrupoActivity extends AppCompatActivity {

    private Grupo grupo;
    private ProgressBar pbMiembros;
    private MaterialButton bNotificarGrupo;
    private AdaptadorMiembros adaptador;
    private final List<Usuario> listaMiembros = new ArrayList<>();
    private final List<String> listaAdmins = new ArrayList<>();
    private FirebaseUser currentUser;
    private MiembrosViewModel miembrosViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableForDarkToolbar(this);
        setContentView(R.layout.activity_miembros_grupo);
        EdgeToEdgeHelper.applyToolbarInsets(this, R.id.appBarLayout, false);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                regresar();
            }
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            grupo = getIntent().getSerializableExtra("grupo", Grupo.class);
        } else {
            grupo = (Grupo) getIntent().getSerializableExtra("grupo");
        }
        if (grupo == null) {
            Toast.makeText(this, "Error al cargar el grupo", Toast.LENGTH_SHORT).show();
            regresar();
            return;
        }

        currentUser = FirebaseAuth.getInstance().getCurrentUser();
        miembrosViewModel = new ViewModelProvider(this).get(MiembrosViewModel.class);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setTitle("Detalles del Grupo");
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        TextView tvNombreGrupoHeader = findViewById(R.id.tvNombreGrupoHeader);
        TextView tvCodigoGrupoHeader = findViewById(R.id.tvCodigoGrupoHeader);
        MaterialButton bCompartirCodigo = findViewById(R.id.bCompartirCodigo);
        bNotificarGrupo = findViewById(R.id.bNotificarGrupo);

        if (tvNombreGrupoHeader != null) tvNombreGrupoHeader.setText(grupo.getNombre());
        if (tvCodigoGrupoHeader != null) {
            tvCodigoGrupoHeader.setText("Código: " + (grupo.getCodigo() != null ? grupo.getCodigo() : "Sin código"));
        }

        if (bCompartirCodigo != null) {
            bCompartirCodigo.setOnClickListener(v -> {
                Intent sendIntent = new Intent(Intent.ACTION_SEND);
                sendIntent.setType("text/plain");
                sendIntent.putExtra(Intent.EXTRA_TEXT, "¡Únete a nuestro coro " + grupo.getNombre() + " en la app Cantos! Código de grupo: " + grupo.getCodigo());
                startActivity(Intent.createChooser(sendIntent, "Invitar al grupo vía..."));
            });
        }

        if (bNotificarGrupo != null) {
            bNotificarGrupo.setOnClickListener(v -> NotificacionesHelper.mostrarDialogoEnviar(
                    this,
                    "grupo",
                    grupo.getUuid(),
                    "Grupo: " + (grupo.getNombre() != null ? grupo.getNombre() : "")
            ));
            actualizarVisibilidadNotificarGrupo();
        }

        RecyclerView rvMiembros = findViewById(R.id.rvMiembros);
        pbMiembros = findViewById(R.id.pbMiembros);

        String currentUid = currentUser != null ? currentUser.getUid() : null;
        rvMiembros.setLayoutManager(new LinearLayoutManager(this));
        adaptador = new AdaptadorMiembros(this, listaMiembros, listaAdmins, grupo.getAdmin_id(), currentUid, this::mostrarMenuOpcionesMiembro);
        rvMiembros.setAdapter(adaptador);

        observarViewModel();
        miembrosViewModel.startListening(grupo, currentUid);
    }

    private void observarViewModel() {
        miembrosViewModel.getIsLoading().observe(this, loading -> {
            if (pbMiembros != null) {
                pbMiembros.setVisibility(Boolean.TRUE.equals(loading) ? View.VISIBLE : View.GONE);
            }
        });

        miembrosViewModel.getAdmins().observe(this, admins -> {
            listaAdmins.clear();
            if (admins != null) {
                listaAdmins.addAll(admins);
            }
            actualizarVisibilidadNotificarGrupo();
            if (adaptador != null) {
                adaptador.notifyDataSetChanged();
            }
        });

        miembrosViewModel.getMiembros().observe(this, miembros -> {
            listaMiembros.clear();
            if (miembros != null) {
                listaMiembros.addAll(miembros);
            }
            if (adaptador != null) {
                adaptador.notifyDataSetChanged();
            }
        });

        miembrosViewModel.getToastMessage().observe(this, msg -> {
            if (msg != null && !msg.isEmpty()) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                miembrosViewModel.clearToastMessage();
            }
        });

        miembrosViewModel.getSalioDelGrupo().observe(this, salio -> {
            if (Boolean.TRUE.equals(salio)) {
                regresar();
            }
        });
    }

    private void actualizarVisibilidadNotificarGrupo() {
        if (bNotificarGrupo == null || grupo == null) return;
        boolean esAdmin = currentUser != null && (
                Objects.equals(currentUser.getUid(), grupo.getAdmin_id())
                        || listaAdmins.contains(currentUser.getUid())
        );
        bNotificarGrupo.setVisibility(esAdmin ? View.VISIBLE : View.GONE);
    }

    private void mostrarMenuOpcionesMiembro(@NonNull View anchor, @NonNull Usuario miembro, boolean miembroEsAdmin) {
        if (grupo == null || miembro.getUid() == null) return;
        String currentUid = currentUser != null ? currentUser.getUid() : null;
        boolean esAutoSalida = currentUid != null && miembro.getUid().equals(currentUid);

        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenuInflater().inflate(R.menu.menu_miembro, popup.getMenu());

        MenuItem itemHacerAdmin = popup.getMenu().findItem(R.id.hacer_admin);
        MenuItem itemQuitarAdmin = popup.getMenu().findItem(R.id.quitar_admin);
        MenuItem itemExpulsar = popup.getMenu().findItem(R.id.expulsar_miembro);

        if (esAutoSalida) {
            if (itemHacerAdmin != null) itemHacerAdmin.setVisible(false);
            if (itemQuitarAdmin != null) itemQuitarAdmin.setVisible(false);
            if (itemExpulsar != null) itemExpulsar.setTitle("Salir del grupo");
        } else {
            if (itemHacerAdmin != null) itemHacerAdmin.setVisible(!miembroEsAdmin);
            if (itemQuitarAdmin != null) itemQuitarAdmin.setVisible(miembroEsAdmin);
            if (itemExpulsar != null) itemExpulsar.setTitle("Expulsar del grupo");
        }

        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.hacer_admin) {
                miembrosViewModel.nombrarAdmin(grupo, miembro);
                return true;
            } else if (id == R.id.quitar_admin) {
                miembrosViewModel.quitarAdmin(grupo, miembro);
                return true;
            } else if (id == R.id.expulsar_miembro) {
                confirmarExpulsarOSalir(miembro, esAutoSalida);
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void confirmarExpulsarOSalir(@NonNull Usuario miembro, boolean esAutoSalida) {
        final String currentUid = currentUser != null ? currentUser.getUid() : null;

        new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                .setTitle(esAutoSalida ? "Salir del grupo" : "Expulsar miembro")
                .setMessage(esAutoSalida
                        ? "¿Estás seguro de que quieres salir de este grupo?"
                        : "¿Estás seguro de que quieres expulsar a " + miembro.getNombre() + " del grupo?")
                .setPositiveButton(esAutoSalida ? "Salir" : "Expulsar",
                        (dialog, which) -> miembrosViewModel.expulsarOSalir(grupo, miembro, currentUid))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            regresar();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void regresar() {
        finish();
        Transiciones.right(this);
    }
}
