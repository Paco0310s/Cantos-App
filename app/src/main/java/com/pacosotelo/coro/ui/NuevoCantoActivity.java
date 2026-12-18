package com.pacosotelo.coro.ui;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.pacosotelo.coro.tools.ChordProHelper;
import com.pacosotelo.coro.tools.Constantes;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.FechaHelper;
import com.pacosotelo.coro.tools.GrupoActivoManager;
import com.pacosotelo.coro.tools.Transiciones;
import com.pacosotelo.coro.tools.TransportadorTonos;
import com.pacosotelo.coro.viewmodel.CantosViewModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class NuevoCantoActivity extends AppCompatActivity {
    private EditText etNombre, etAutor, etLetra;
    private AutoCompleteTextView etTono;
    private Button bAgregar;
    private CantosViewModel cantosViewModel;
    private int tipo = 0;
    private Canto canto;
    private ArrayList<String> momentos, tiempos;
    private boolean[] checkedItemsMomentos, checkedItemsTiempos;
    private String[] arrayMomentos, arrayTiempos;
    private ArrayList<String> momentosSeleccionados, tiemposSeleccionados;
    private boolean isHighlighting = false;
    private boolean guardandoCanto = false;
    private boolean retornarResultado = false;
    private String nombreInicial = "";
    private String autorInicial = "";
    private String tonoInicial = "";
    private String letraInicial = "";
    private List<String> momentosIniciales = new ArrayList<>();
    private List<String> tiemposIniciales = new ArrayList<>();
    FirebaseUser currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableForDarkToolbar(this);
        setContentView(R.layout.activity_nuevocanto);
        EdgeToEdgeHelper.applyToolbarInsets(this, R.id.appBarLayout, true);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackPress();
            }
        });

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        etNombre = findViewById(R.id.etNombre);
        etAutor = findViewById(R.id.etAutor);
        etTono = findViewById(R.id.etTono);
        etLetra = findViewById(R.id.etLetra);
        bAgregar = findViewById(R.id.bAgregar);

        if (etTono != null) {
            ArrayAdapter<String> adapterTonos = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, Constantes.tonos);
            etTono.setAdapter(adapterTonos);
        }

        if (etLetra != null) {
            etLetra.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    resaltarSintaxis(s);
                }
            });
        }
        //listaMomentos = findViewById(R.id.listaMomentos);
        //listaTiempos = findViewById(R.id.listaTiempos);

        ActionBar actionBar = getSupportActionBar();
        assert actionBar != null;
        actionBar.setDisplayHomeAsUpEnabled(true);

        momentos = new ArrayList<>();
        momentosSeleccionados = new ArrayList<>();
        tiempos = new ArrayList<>();
        tiemposSeleccionados = new ArrayList<>();

        inicializarFirebase();

        Bundle datos = this.getIntent().getExtras();

        currentUser = FirebaseAuth.getInstance().getCurrentUser();

        tipo = (datos != null) ? datos.getInt("tipo", 0) : 0;
        retornarResultado = (datos != null) && datos.getBoolean("retornarResultado", false);

        switch (tipo) {
            case 0:
                actionBar.setTitle(R.string.nuevo_canto);
                nuevoCanto();
                break;
            case 1:
                actionBar.setTitle(R.string.modificar_canto);
                modificarCanto();
                break;
            case 2:
                actionBar.setTitle(R.string.copiar_canto);
                copiarCanto();
                break;
        }
        capturarEstadoInicial();
    }

    public boolean onCreateOptionsMenu(Menu menu){
        getMenuInflater().inflate(R.menu.menu_nuevo,menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.comillas) {
            String letra = etLetra.getText() != null ? etLetra.getText().toString() : "";
            if (ChordProHelper.esChordPro(letra)) {
                Toast.makeText(this, "Este canto usa ChordPro ([acorde]); no requiere comillas", Toast.LENGTH_SHORT).show();
            } else {
                etLetra.setText(TransportadorTonos.alternarComillas(letra));
                resaltarSintaxis(etLetra.getText());
            }
            return true;
        } else if (id == R.id.transportarTono) {
            mostrarDialogoTransportarRapido();
            return true;
        } else if (id == R.id.convertirChordPro) {
            String letra = etLetra.getText() != null ? etLetra.getText().toString() : "";
            if (letra.trim().isEmpty()) {
                Toast.makeText(this, "Escribe la letra primero", Toast.LENGTH_SHORT).show();
            } else if (ChordProHelper.esChordPro(letra) && !letra.contains("'")) {
                Toast.makeText(this, "Este canto ya está en formato ChordPro", Toast.LENGTH_SHORT).show();
            } else {
                final String letraAnterior = letra;
                etLetra.setText(ChordProHelper.convertirAChordPro(letra));
                resaltarSintaxis(etLetra.getText());
                Snackbar.make(findViewById(android.R.id.content),
                                "Convertido a ChordPro. Revisa los acordes antes de guardar.",
                                Snackbar.LENGTH_LONG)
                        .setAction("Deshacer", v -> {
                            etLetra.setText(letraAnterior);
                            resaltarSintaxis(etLetra.getText());
                        })
                        .show();
            }
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onSupportNavigateUp() {
        handleBackPress();
        return false;
    }

    private void inicializarFirebase() {
        cantosViewModel = new ViewModelProvider(this).get(CantosViewModel.class);

        cantosViewModel.getMomentos().observe(this, lista -> {
            if (lista == null) return;
            momentos.clear();
            momentos.addAll(lista);
            arrayMomentos = momentos.toArray(new String[0]);
            checkedItemsMomentos = new boolean[arrayMomentos.length];

            List<String> origen = (tipo == 1 || tipo == 2) && canto != null ? canto.getMomentos() : null;
            if (origen != null) {
                for (int i = 0; i < arrayMomentos.length; i++) {
                    checkedItemsMomentos[i] = origen.contains(arrayMomentos[i]);
                }
            }
        });

        cantosViewModel.getTiempos().observe(this, lista -> {
            if (lista == null) return;
            tiempos.clear();
            tiempos.addAll(lista);
            arrayTiempos = tiempos.toArray(new String[0]);
            checkedItemsTiempos = new boolean[arrayTiempos.length];

            List<String> origen = (tipo == 1 || tipo == 2) && canto != null ? canto.getTiempos() : null;
            if (origen != null) {
                for (int i = 0; i < arrayTiempos.length; i++) {
                    checkedItemsTiempos[i] = origen.contains(arrayTiempos[i]);
                }
            }
        });

        cantosViewModel.loadMomentosYTiempos();
    }

    private void nuevoCanto() {
        bAgregar.setText(R.string.guardar);

//        dr.addListenerForSingleValueEvent(new ValueEventListener() {
//            @Override
//            public void onDataChange(@NonNull DataSnapshot snapshot) {
//                if(snapshot.exists()) {
//                    maxid = (snapshot.getChildrenCount());
//                }
//            }
//
//            @Override
//            public void onCancelled(@NonNull DatabaseError error) {
//
//            }
//        });
    }

    private void modificarCanto() {
        bAgregar.setText(R.string.modificar);
        cargarDatosDesdeCanto(obtenerCantoDelIntent());
    }

    private void copiarCanto() {
        bAgregar.setText(R.string.guardar_en_repertorio);
        cargarDatosDesdeCanto(obtenerCantoDelIntent());
    }

    private Canto obtenerCantoDelIntent() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return this.getIntent().getSerializableExtra("canto", Canto.class);
        }
        return (Canto) this.getIntent().getSerializableExtra("canto");
    }

    private void cargarDatosDesdeCanto(Canto origen) {
        canto = origen;
        if (canto != null) {
            if (canto.getNombre() != null) etNombre.setText(canto.getNombre());
            if (canto.getAutor() != null && etAutor != null) etAutor.setText(canto.getAutor());
            if (canto.getTono() != null && etTono != null) etTono.setText(canto.getTono(), false);
            if (canto.getLetra() != null) {
                etLetra.setText(canto.getLetra());
                resaltarSintaxis(etLetra.getText());
            }

            if (canto.getMomentos() != null) {
                momentosSeleccionados.clear();
                momentosSeleccionados.addAll(canto.getMomentos());
            }

            if (canto.getTiempos() != null) {
                tiemposSeleccionados.clear();
                tiemposSeleccionados.addAll(canto.getTiempos());
            }
            actualizarEtiquetasVisibles();
        }
    }

    private void capturarEstadoInicial() {
        nombreInicial = textoDe(etNombre);
        autorInicial = textoDe(etAutor);
        tonoInicial = textoDe(etTono);
        letraInicial = textoDe(etLetra);
        momentosIniciales = new ArrayList<>(momentosSeleccionados);
        tiemposIniciales = new ArrayList<>(tiemposSeleccionados);
    }

    private String textoDe(EditText field) {
        return (field != null && field.getText() != null) ? field.getText().toString() : "";
    }

    private boolean tieneCambiosSinGuardar() {
        return !textoDe(etNombre).equals(nombreInicial)
                || !textoDe(etAutor).equals(autorInicial)
                || !textoDe(etTono).equals(tonoInicial)
                || !textoDe(etLetra).equals(letraInicial)
                || !momentosSeleccionados.equals(momentosIniciales)
                || !tiemposSeleccionados.equals(tiemposIniciales);
    }

    private void handleBackPress() {
        if (tieneCambiosSinGuardar()) {
            new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                    .setTitle("¿Descartar cambios?")
                    .setMessage("Tienes cambios sin guardar. Si sales ahora se perderán.")
                    .setPositiveButton("Descartar", (d, w) -> salirSinConfirmar())
                    .setNegativeButton("Seguir editando", null)
                    .show();
            return;
        }
        salirSinConfirmar();
    }

    private void salirSinConfirmar() {
        switch (tipo) {
            case 0:
            case 2:
                regresar_lista();
                break;
            case 1:
                if (retornarResultado) {
                    regresar_lista();
                } else {
                    verCanto();
                }
                break;
        }
    }

    private void regresar_lista() {
        finish();
        Transiciones.right(this);
    }

    private void verCanto() {
        Intent i = new Intent(NuevoCantoActivity.this, CantoActivity.class);
        i.putExtra("canto", canto);
        startActivity(i);
        Transiciones.right(this);
        finish();
    }

    private void mostrarDialogoTransportarRapido() {
        TransportadorTonos.mostrarDialogoRapido(this, new TransportadorTonos.Callback() {
            @Override
            public String getTonoActual() {
                if (etTono != null && etTono.getText() != null && !etTono.getText().toString().trim().isEmpty()) {
                    return etTono.getText().toString().trim();
                }
                return canto != null ? canto.getTono() : null;
            }

            @Override
            public void onBajarMedioTono() {
                aplicarMedioTono(false);
            }

            @Override
            public void onSubirMedioTono() {
                aplicarMedioTono(true);
            }

            @Override
            public void onAbrirAvanzado() {
                mostrarDialogoTransportar();
            }
        });
    }

    private void aplicarMedioTono(boolean subir) {
        if (etLetra == null || etLetra.getText() == null) return;
        String letraActual = etLetra.getText().toString();
        String nuevaLetra = TransportadorTonos.transponerTexto(letraActual, subir);
        etLetra.setText(nuevaLetra);
        resaltarSintaxis(etLetra.getText());

        if (etTono != null && etTono.getText() != null && !etTono.getText().toString().trim().isEmpty()) {
            String nuevoTono = TransportadorTonos.transponerTonoSimple(etTono.getText().toString(), subir);
            etTono.setText(nuevoTono, false);
            if (canto != null) {
                canto.setTono(nuevoTono);
            }
        }
    }

    private void mostrarDialogoTransportar() {
        String tonoActual = (etTono != null && etTono.getText() != null && !etTono.getText().toString().trim().isEmpty())
                ? etTono.getText().toString().trim()
                : (canto != null ? canto.getTono() : null);
        String letraActual = etLetra != null && etLetra.getText() != null ? etLetra.getText().toString() : "";

        TransportadorTonos.mostrarDialogoAvanzado(this, tonoActual, letraActual, (origen, destino, nuevoTono) -> {
            if (etLetra != null && etLetra.getText() != null) {
                etLetra.setText(TransportadorTonos.transponerEntreTonos(etLetra.getText().toString(), origen, destino));
                resaltarSintaxis(etLetra.getText());
            }
            if (etTono != null) {
                etTono.setText(nuevoTono, false);
            }
            if (canto != null) {
                canto.setTono(nuevoTono);
            }
        });
    }

    public void agregarCanto(View view) {
        if (guardandoCanto) {
            return;
        }

        if (etNombre.getText() == null || etNombre.getText().toString().trim().isEmpty()) {
            etNombre.setError("Requerido");
            return;
        }

        if (etLetra.getText() == null || etLetra.getText().toString().trim().isEmpty()) {
            etLetra.setError("Requerido");
            return;
        }

        if (currentUser == null) {
            currentUser = FirebaseAuth.getInstance().getCurrentUser();
        }
        if (currentUser == null) {
            Toast.makeText(this, getString(R.string.msg_no_usuario), Toast.LENGTH_SHORT).show();
            return;
        }

        guardandoCanto = true;
        if (bAgregar != null) bAgregar.setEnabled(false);

        GrupoActivoManager.resolveGrupoActivo(this, resolvedGrupo -> {
            guardandoCanto = false;
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (bAgregar != null) bAgregar.setEnabled(true);

            if (resolvedGrupo.isEmpty()) {
                Toast.makeText(this, getString(R.string.msg_grupo_necesario_canto), Toast.LENGTH_SHORT).show();
                return;
            }
            ejecutarGuardadoCanto(resolvedGrupo);
        });
    }

    private void ejecutarGuardadoCanto(@NonNull String grupoId) {
        Canto canto_mod = new Canto();
        canto_mod.setApp("");
        canto_mod.setGrupo_id(grupoId);
        canto_mod.setNombre(etNombre.getText().toString().trim());
        if (etAutor != null) canto_mod.setAutor(etAutor.getText().toString().trim());
        if (etTono != null) canto_mod.setTono(etTono.getText().toString().trim());
        canto_mod.setLetra(etLetra.getText().toString().trim());
        canto_mod.setMomentos(new ArrayList<>(momentosSeleccionados));
        canto_mod.setTiempos(new ArrayList<>(tiemposSeleccionados));

        String fechaIso = FechaHelper.ahoraIso();

        switch (tipo) {
            case 0:
                canto_mod.setId(UUID.randomUUID().toString());
                canto_mod.setCreado_por(currentUser.getUid());
                canto_mod.setModificado_por(currentUser.getUid());
                canto_mod.setFecha_creacion(fechaIso);

                cantosViewModel.saveCanto(canto_mod, msg -> Toast.makeText(getApplicationContext(),
                        getString(R.string.msg_error_guardar, msg), Toast.LENGTH_LONG).show());
                Log.d("FIREBASE_TRACE", "=====================> DATOS GUARDADOS CON ÉXITO: Canto (" + canto_mod.getId() + ")");
                Toast.makeText(this, "Canto agregado", Toast.LENGTH_SHORT).show();

                etNombre.setText("");
                etLetra.setText("");
                if (etAutor != null) etAutor.setText("");
                if (etTono != null) etTono.setText("", false);

                // Limpiar las listas de momentos y tiempos
                momentosSeleccionados.clear();
                tiemposSeleccionados.clear();

                // Limpiar las selecciones de los checkboxes
                if (checkedItemsMomentos != null) {
                    for (int i = 0; i < checkedItemsMomentos.length; i++) {
                        checkedItemsMomentos[i] = false;
                    }
                }
                if (checkedItemsTiempos != null) {
                    for (int i = 0; i < checkedItemsTiempos.length; i++) {
                        checkedItemsTiempos[i] = false;
                    }
                }
                actualizarEtiquetasVisibles();
                capturarEstadoInicial();
                break;
            case 1:
                if (canto == null || canto.getId() == null || canto.getId().trim().isEmpty()) {
                    Toast.makeText(this, "Error al identificar el canto", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (canto.getGrupo_id() != null
                        && !canto.getGrupo_id().trim().isEmpty()
                        && !canto.getGrupo_id().equals(grupoId)) {
                    Toast.makeText(this, getString(R.string.msg_no_modificar_canto), Toast.LENGTH_SHORT).show();
                    return;
                }
                canto_mod.setId(canto.getId());
                canto_mod.setApp(canto.getApp() != null ? canto.getApp() : "");
                canto_mod.setCreado_por(canto.getCreado_por());
                canto_mod.setFecha_creacion(canto.getFecha_creacion());
                canto_mod.setModificado_por(currentUser.getUid());
                canto_mod.setFecha_modificacion(fechaIso);

                cantosViewModel.saveCanto(canto_mod, msg -> Toast.makeText(getApplicationContext(),
                        getString(R.string.msg_error_guardar, msg), Toast.LENGTH_LONG).show());
                Log.d("FIREBASE_TRACE", "=====================> DATOS ACTUALIZADOS CON ÉXITO: Canto (" + canto_mod.getId() + ")");
                Toast.makeText(this, "Canto modificado", Toast.LENGTH_SHORT).show();

                canto = canto_mod;
                if (retornarResultado) {
                    Intent resultData = new Intent();
                    resultData.putExtra("canto", canto_mod);
                    setResult(RESULT_OK, resultData);
                    regresar_lista();
                } else {
                    verCanto();
                }
                break;
            case 2:
                canto_mod.setId(UUID.randomUUID().toString());
                canto_mod.setCreado_por(currentUser.getUid());
                canto_mod.setModificado_por(currentUser.getUid());
                canto_mod.setFecha_creacion(fechaIso);

                cantosViewModel.saveCanto(canto_mod, msg -> Toast.makeText(getApplicationContext(),
                        getString(R.string.msg_error_guardar, msg), Toast.LENGTH_LONG).show());
                Log.d("FIREBASE_TRACE", "=====================> CANTO COPIADO A REPERTORIO: (" + canto_mod.getId() + ")");
                Toast.makeText(this, getString(R.string.msg_canto_copiado_repertorio), Toast.LENGTH_SHORT).show();

                canto = canto_mod;
                verCanto();
                break;
        }
    }

    private void actualizarEtiquetasVisibles() {
        TextView tvMomentosSeleccionados = findViewById(R.id.tvMomentosSeleccionados);
        TextView tvTiemposSeleccionados = findViewById(R.id.tvTiemposSeleccionados);

        if (tvMomentosSeleccionados != null) {
            if (momentosSeleccionados != null && !momentosSeleccionados.isEmpty()) {
                tvMomentosSeleccionados.setVisibility(View.VISIBLE);
                tvMomentosSeleccionados.setText("Momentos: " + TextUtils.join(", ", momentosSeleccionados));
            } else {
                tvMomentosSeleccionados.setVisibility(View.GONE);
            }
        }

        if (tvTiemposSeleccionados != null) {
            if (tiemposSeleccionados != null && !tiemposSeleccionados.isEmpty()) {
                tvTiemposSeleccionados.setVisibility(View.VISIBLE);
                tvTiemposSeleccionados.setText("Tiempos: " + TextUtils.join(", ", tiemposSeleccionados));
            } else {
                tvTiemposSeleccionados.setVisibility(View.GONE);
            }
        }
    }

    public void mostrarMomentos(View view) {
        if (arrayMomentos == null) {
            Toast.makeText(this, "Cargando momentos...", Toast.LENGTH_SHORT).show();
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Momentos:");

        if (checkedItemsMomentos != null && arrayMomentos != null) {
            for (int i = 0; i < arrayMomentos.length; i++) {
                checkedItemsMomentos[i] = momentosSeleccionados.contains(arrayMomentos[i]);
            }
        }

        builder.setMultiChoiceItems(arrayMomentos, checkedItemsMomentos, (dialog, which, isChecked) -> {
            if (checkedItemsMomentos != null && which < checkedItemsMomentos.length) {
                checkedItemsMomentos[which] = isChecked;
            }
        });

        builder.setPositiveButton(R.string.aceptar, (dialog, which) -> {
            momentosSeleccionados.clear();
            if (checkedItemsMomentos != null && arrayMomentos != null) {
                for (int i = 0; i < checkedItemsMomentos.length; i++) {
                    if (checkedItemsMomentos[i]) {
                        momentosSeleccionados.add(arrayMomentos[i]);
                    }
                }
            }
            actualizarEtiquetasVisibles();
        });

        builder.setNegativeButton(R.string.cancelar, null);

        AlertDialog dialog = builder.create();
        dialog.show();
    }

    public void mostrarTiempos(View view) {
        if (arrayTiempos == null) {
            Toast.makeText(this, "Cargando tiempos...", Toast.LENGTH_SHORT).show();
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Tiempos:");

        if (checkedItemsTiempos != null && arrayTiempos != null) {
            for (int i = 0; i < arrayTiempos.length; i++) {
                checkedItemsTiempos[i] = tiemposSeleccionados.contains(arrayTiempos[i]);
            }
        }

        builder.setMultiChoiceItems(arrayTiempos, checkedItemsTiempos, (dialog, which, isChecked) -> {
            if (checkedItemsTiempos != null && which < checkedItemsTiempos.length) {
                checkedItemsTiempos[which] = isChecked;
            }
        });

        builder.setPositiveButton(R.string.aceptar, (dialog, which) -> {
            tiemposSeleccionados.clear();
            if (checkedItemsTiempos != null && arrayTiempos != null) {
                for (int i = 0; i < checkedItemsTiempos.length; i++) {
                    if (checkedItemsTiempos[i]) {
                        tiemposSeleccionados.add(arrayTiempos[i]);
                    }
                }
            }
            actualizarEtiquetasVisibles();
        });

        builder.setNegativeButton(R.string.cancelar, null);

        AlertDialog dialog = builder.create();
        dialog.show();
    }

    private void resaltarSintaxis(Editable s) {
        if (s == null || isHighlighting) return;
        isHighlighting = true;
        TransportadorTonos.resaltarSintaxis(this, s);
        isHighlighting = false;
    }
}