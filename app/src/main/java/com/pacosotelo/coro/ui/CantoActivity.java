package com.pacosotelo.coro.ui;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.modelos.Esquema;
import com.pacosotelo.coro.repository.GruposRepository;
import com.pacosotelo.coro.tools.CantoGestureHelper;
import com.pacosotelo.coro.tools.ChordProHelper;
import com.pacosotelo.coro.tools.ChordProView;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.FavoritosManager;
import com.pacosotelo.coro.tools.GrupoActivoManager;
import com.pacosotelo.coro.tools.MenuHelper;
import com.pacosotelo.coro.tools.TemplatePDF;
import com.pacosotelo.coro.tools.Transiciones;
import com.pacosotelo.coro.tools.TransportadorTonos;
import com.pacosotelo.coro.viewmodel.CantosViewModel;
import com.pacosotelo.coro.viewmodel.GruposViewModel;

import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class CantoActivity extends AppCompatActivity {
    private static final String PREFS_CANTO = "canto_prefs";
    private static final String KEY_TAM_LETRA = "tam_letra_sp";
    private static final int TAM_LETRA_DEFAULT = 16;
    private static final int TAM_LETRA_MIN = 10;
    private static final int TAM_LETRA_MAX = 72;

    private final ExecutorService pdfExecutor = Executors.newSingleThreadExecutor();
    private EditText eLetra;
    private ChordProView chordProView;
    private TextView tvCantoNombre, tvCantoAutor, tvCantoTono, tvCantoMomentos, tvCantoTiempos;
    private ScrollView scrollCanto;
    private View cardCanto;
    private View appBarView;
    private String letra;
    private int ValorTexto = 0;
    private float currentTextSize = 0f;
    private CantoGestureHelper gestureHelper;
    private CantosViewModel cantosViewModel;
    private GruposViewModel gruposViewModel;
    private boolean accionPendienteCopiarCanto = false;
    private Canto canto;
    private Esquema esquema;
    private boolean tonosQuitados = false;
    private MenuItem menuItemFavorito;
    private boolean esFavorito = false;
    private FloatingActionButton bAtras, bSiguiente;
    private boolean bandera;
    private AtomicInteger indice;
    private ArrayList<Canto> listaCantos;

    private final ActivityResultLauncher<Intent> editarCantoEsquemaLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                Canto actualizado;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    actualizado = result.getData().getSerializableExtra("canto", Canto.class);
                } else {
                    actualizado = (Canto) result.getData().getSerializableExtra("canto");
                }
                if (actualizado == null) return;
                canto = actualizado;
                if (listaCantos != null && indice != null) {
                    int idx = indice.get();
                    if (idx >= 0 && idx < listaCantos.size()) {
                        listaCantos.set(idx, actualizado);
                    }
                }
                tonosQuitados = false;
                invalidateOptionsMenu();
                barra();
                letra();
                actualizarEstadoFavorito();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        EdgeToEdgeHelper.enableForDarkToolbar(this);
        setContentView(R.layout.activity_canto);
        EdgeToEdgeHelper.applyToolbarInsets(this, R.id.appBarLayout, true);

        SharedPreferences prefs = getSharedPreferences(PREFS_CANTO, MODE_PRIVATE);
        ValorTexto = Math.max(TAM_LETRA_MIN, Math.min(TAM_LETRA_MAX, prefs.getInt(KEY_TAM_LETRA, TAM_LETRA_DEFAULT)));
        currentTextSize = ValorTexto;

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                regresar();
            }
        });

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        Objects.requireNonNull(getSupportActionBar()).setDisplayHomeAsUpEnabled(true);

        eLetra = findViewById(R.id.eLetra);
        chordProView = findViewById(R.id.chordProView);
        aplicarTamanoLetra(ValorTexto);
        tvCantoNombre = findViewById(R.id.tvCantoNombre);
        tvCantoAutor = findViewById(R.id.tvCantoAutor);
        tvCantoTono = findViewById(R.id.tvCantoTono);
        tvCantoMomentos = findViewById(R.id.tvCantoMomentos);
        tvCantoTiempos = findViewById(R.id.tvCantoTiempos);
        scrollCanto = findViewById(R.id.scrollCanto);
        cardCanto = findViewById(R.id.cardCanto);
        appBarView = findViewById(R.id.app_bar);

        gestureHelper = new CantoGestureHelper(this, new CantoGestureHelper.Listener() {
            @Override
            public float getCurrentTextSize() {
                if (currentTextSize == 0f) {
                    currentTextSize = (ValorTexto == 0) ? TAM_LETRA_DEFAULT : ValorTexto;
                }
                return currentTextSize;
            }

            @Override
            public void onTextSizeChanged(float newSizeSp) {
                currentTextSize = newSizeSp;
                ValorTexto = Math.round(newSizeSp);
                aplicarTamanoLetra(ValorTexto);
            }

            @Override
            public void onSwipeNext() {
                irAlSiguienteCanto();
            }

            @Override
            public void onSwipePrevious() {
                irAlCantoAnterior();
            }
        });
        eLetra.setOnTouchListener((v, event) -> gestureHelper.onTextTouch(v, event));
        if (chordProView != null) {
            chordProView.setOnTouchListener((v, event) -> gestureHelper.onTextTouch(v, event));
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            canto = this.getIntent().getSerializableExtra("canto", Canto.class);
        } else {
            canto = (Canto) this.getIntent().getSerializableExtra("canto");
        }
        cantosViewModel = new ViewModelProvider(this).get(CantosViewModel.class);
        cantosViewModel.getDeleteSuccess().observe(this, success -> {
            if (success) {
                Toast.makeText(CantoActivity.this, getString(R.string.msg_canto_eliminado), Toast.LENGTH_SHORT).show();
                regresar();
            }
        });
        
        cantosViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                cantosViewModel.clearErrorMessage();
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
            }
        });

        gruposViewModel = new ViewModelProvider(this).get(GruposViewModel.class);
        gruposViewModel.getGroupCreatedMessage().observe(this, mensaje -> {
            if (mensaje != null && !mensaje.isEmpty()) {
                Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show();
                gruposViewModel.clearGroupCreatedMessage();
            }
        });

        gruposViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                accionPendienteCopiarCanto = false;
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
                gruposViewModel.clearErrorMessage();
            }
        });

        gruposViewModel.getGroupOperationSuccess().observe(this, success -> {
            if (Boolean.TRUE.equals(success)) {
                gruposViewModel.clearGroupOperationSuccess();
                if (accionPendienteCopiarCanto && !GrupoActivoManager.getCached(this).isEmpty()) {
                    accionPendienteCopiarCanto = false;
                    abrirEditorCopiaCanto();
                }
            }
        });

        bandera = this.getIntent().getBooleanExtra("bandera", false);

        if(bandera) {
            bAtras = findViewById(R.id.fabAntes);
            bSiguiente = findViewById(R.id.fabSiguiente);
            bAtras.setVisibility(View.VISIBLE);
            bSiguiente.setVisibility(View.VISIBLE);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                esquema = this.getIntent().getSerializableExtra("esquema", Esquema.class);
            } else {
                esquema = (Esquema) this.getIntent().getSerializableExtra("esquema");
            }
            
            // Recibimos la lista de cantos resuelta
            if (this.getIntent().hasExtra("listaCantos")) {
                listaCantos = (ArrayList<Canto>) this.getIntent().getSerializableExtra("listaCantos");
            }

            indice = new AtomicInteger(this.getIntent().getIntExtra("indice", 0));

            verificar(indice.get());

            bAtras.setOnClickListener(view -> irAlCantoAnterior());

            bSiguiente.setOnClickListener(view -> irAlSiguienteCanto());
        } else {
            mostrarCantoActual();
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (bandera && gestureHelper != null && listaCantos != null && listaCantos.size() > 1
                && gestureHelper.handleSwipeDispatch(ev, appBarView)) {
            MotionEvent cancelEvent = MotionEvent.obtain(ev);
            cancelEvent.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancelEvent);
            cancelEvent.recycle();
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    private void irAlCantoAnterior() {
        if (listaCantos == null || indice == null || indice.get() <= 0) {
            animarReboteBorde(1);
            return;
        }
        indice.getAndDecrement();
        verificar(indice.get());
        if (scrollCanto != null) {
            scrollCanto.scrollTo(0, 0);
        }
        animarCambioCanto(-1);
    }

    private void irAlSiguienteCanto() {
        if (listaCantos == null || indice == null || indice.get() >= listaCantos.size() - 1) {
            animarReboteBorde(-1);
            return;
        }
        indice.getAndIncrement();
        verificar(indice.get());
        if (scrollCanto != null) {
            scrollCanto.scrollTo(0, 0);
        }
        animarCambioCanto(1);
    }

    private void animarCambioCanto(int direccion) {
        if (cardCanto == null) return;
        float density = getResources().getDisplayMetrics().density;
        cardCanto.animate().cancel();
        cardCanto.setTranslationX(direccion * 60f * density);
        cardCanto.setAlpha(0.25f);
        cardCanto.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(180L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void animarReboteBorde(int direccion) {
        if (cardCanto == null) return;
        float density = getResources().getDisplayMetrics().density;
        cardCanto.animate().cancel();
        cardCanto.animate()
                .translationX(direccion * 14f * density)
                .setDuration(80L)
                .withEndAction(() -> cardCanto.animate()
                        .translationX(0f)
                        .setDuration(120L)
                        .setInterpolator(new DecelerateInterpolator())
                        .start())
                .start();
    }

    private void verificar(int indice) {
        if (listaCantos == null || listaCantos.isEmpty()) {
            bAtras.setVisibility(View.INVISIBLE);
            bSiguiente.setVisibility(View.INVISIBLE);
            barra();
            letra();
            return;
        }

        int safeIndex = Math.max(0, Math.min(indice, listaCantos.size() - 1));
        if (this.indice != null) {
            this.indice.set(safeIndex);
        }
        bAtras.setVisibility(safeIndex == 0 ? View.INVISIBLE : View.VISIBLE);
        bSiguiente.setVisibility(safeIndex >= listaCantos.size() - 1 ? View.INVISIBLE : View.VISIBLE);

        canto = listaCantos.get(safeIndex);

        barra();
        letra();
        actualizarEstadoFavorito();
    }

    public void regresar() {
        finish();
        Transiciones.right(this);
    }

    @Override
    public boolean onSupportNavigateUp() {
        regresar();
        return false;
    }

    @Override
    public boolean onCreateOptionsMenu(@NonNull Menu menu){
        getMenuInflater().inflate(R.menu.menu_canto,menu);
        menuItemFavorito = menu.findItem(R.id.favorito);
        actualizarEstadoFavorito();
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        if (FavoritosManager.isGuest()) {
            MenuItem modItem = menu.findItem(R.id.modificar);
            MenuItem delItem = menu.findItem(R.id.eliminar);
            if (modItem != null) modItem.setVisible(false);
            if (delItem != null) delItem.setVisible(false);
        }
        MenuItem quitarItem = menu.findItem(R.id.quitarTonos);
        if (quitarItem != null) {
            quitarItem.setTitle(tonosQuitados ? R.string.ver_tonos : R.string.quitar_tonos);
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @SuppressLint("NonConstantResourceId")
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.favorito) {
            toggleFavorito();
        } else if (itemId == R.id.pdf) {
            crearPDF();
        } else if (itemId == R.id.modificar) {
            modificarCanto();
        } else if (itemId == R.id.copiarAMiRepertorio) {
            copiarCantoAMiRepertorio();
        } else if (itemId == R.id.eliminar) {
            if(bandera) {
                Toast.makeText(this, getString(R.string.msg_no_eliminar), Toast.LENGTH_SHORT).show();
            } else {
                eliminarCanto();
            }
        } else if (itemId == R.id.quitarTonos) {
            quitarTonos(item);
        } else if (itemId == R.id.transportarTono) {
            mostrarDialogoTransportarRapido();
        } else if (itemId == R.id.tamanoLetra) {
            mostrarDialogoTamanoLetra();
        }
        return super.onOptionsItemSelected(item);
    }

    private void mostrarCantoActual() {
        if (canto != null) {
            barra();
            letra();
            actualizarEstadoFavorito();
        }
    }

    private void actualizarEstadoFavorito() {
        if (canto == null || canto.getId() == null || canto.getId().trim().isEmpty()) {
            esFavorito = false;
            actualizarIconoFavorito();
            return;
        }
        final String cantoId = canto.getId();
        FavoritosManager.isFavorite(this, cantoId, isFav -> {
            if (isFinishing() || isDestroyed()) return;
            if (canto != null && cantoId.equals(canto.getId())) {
                esFavorito = isFav;
                actualizarIconoFavorito();
            }
        });
    }

    private void toggleFavorito() {
        if (canto == null) return;
        FavoritosManager.toggleFavorite(this, canto, newState -> {
            if (isFinishing() || isDestroyed()) return;
            esFavorito = newState;
            actualizarIconoFavorito();
            Toast.makeText(
                    this,
                    newState ? "Agregado a favoritos" : "Quitado de favoritos",
                    Toast.LENGTH_SHORT
            ).show();
        });
    }

    private void actualizarIconoFavorito() {
        if (menuItemFavorito == null) return;
        menuItemFavorito.setIcon(esFavorito ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        menuItemFavorito.setTitle(esFavorito ? "Quitar de favoritos" : "Agregar a favoritos");
    }

    private void barra() {
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null && canto != null) {
            actionBar.setTitle(canto.getNombre());
        }
    }

    private void letra() {
        if (canto == null) return;
        this.letra = canto.getLetra();

        eLetra.setFocusable(false);
        eLetra.setCursorVisible(false);

        if (tvCantoNombre != null && canto.getNombre() != null) {
            tvCantoNombre.setText(canto.getNombre());
        }

        if (tvCantoAutor != null) {
            if (canto.getAutor() != null && !canto.getAutor().trim().isEmpty()) {
                tvCantoAutor.setVisibility(View.VISIBLE);
                tvCantoAutor.setText("Autor: " + canto.getAutor().trim());
            } else {
                tvCantoAutor.setVisibility(View.GONE);
            }
        }

        if (tvCantoTono != null) {
            if (canto.getTono() != null && !canto.getTono().trim().isEmpty()) {
                tvCantoTono.setVisibility(View.VISIBLE);
                tvCantoTono.setText("Tono: " + canto.getTono().trim());
            } else {
                tvCantoTono.setVisibility(View.GONE);
            }
        }

        if (tvCantoMomentos != null) {
            if (canto.getMomentos() != null && !canto.getMomentos().isEmpty()) {
                tvCantoMomentos.setVisibility(View.VISIBLE);
                tvCantoMomentos.setText(TextUtils.join(", ", canto.getMomentos()));
            } else {
                tvCantoMomentos.setVisibility(View.GONE);
            }
        }

        if (tvCantoTiempos != null) {
            if (canto.getTiempos() != null && !canto.getTiempos().isEmpty()) {
                tvCantoTiempos.setVisibility(View.VISIBLE);
                tvCantoTiempos.setText(TextUtils.join(", ", canto.getTiempos()));
            } else {
                tvCantoTiempos.setVisibility(View.GONE);
            }
        }

        mostrarLetraFormateada();
    }

    private void mostrarLetraFormateada() {
        String base = letra != null ? letra : "";

        if (ValorTexto == 0) {
            ValorTexto = TAM_LETRA_DEFAULT;
            currentTextSize = ValorTexto;
        }
        if (currentTextSize == 0f) {
            currentTextSize = ValorTexto;
        }
        aplicarTamanoLetra(ValorTexto);

        if (ChordProHelper.esChordPro(base) && chordProView != null) {
            eLetra.setVisibility(View.GONE);
            chordProView.setVisibility(View.VISIBLE);
            chordProView.setContenido(base, !tonosQuitados);
            if (tonosQuitados) {
                eLetra.setText(TransportadorTonos.quitarTonos(base));
            }
            return;
        }

        if (chordProView != null) {
            chordProView.setVisibility(View.GONE);
        }
        eLetra.setVisibility(View.VISIBLE);

        if (tonosQuitados) {
            eLetra.setText(TransportadorTonos.quitarTonos(base));
            return;
        }

        eLetra.setText(TransportadorTonos.formatearLetraLectura(this, base));
    }

    private void crearPDF() {
        if (canto == null) return;
        String nombre = canto.getNombre() != null ? canto.getNombre() : "Canto";
        String autor = canto.getAutor() != null ? canto.getAutor().trim() : "";
        String tono = "";
        if (tvCantoTono != null && tvCantoTono.getVisibility() == View.VISIBLE && tvCantoTono.getText() != null) {
            tono = tvCantoTono.getText().toString().trim();
        } else if (canto.getTono() != null && !canto.getTono().trim().isEmpty()) {
            tono = "Tono: " + canto.getTono().trim();
        }
        String texto;
        if (tonosQuitados) {
            texto = (eLetra != null && eLetra.getText() != null) ? eLetra.getText().toString() : "";
        } else if (letra != null) {
            texto = letra;
        } else {
            texto = canto.getLetra() != null ? canto.getLetra() : "";
        }

        TemplatePDF.exportarCantoAsync(this, pdfExecutor, nombre, autor, tono, texto);
    }

    private void modificarCanto() {
        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();

        if (usuario == null) {
            Toast.makeText(CantoActivity.this, getString(R.string.msg_no_usuario),
                    Toast.LENGTH_SHORT).show();
            return;
        }

        if (canto == null) {
            return;
        }

        GrupoActivoManager.resolveGrupoActivo(this, grupoActivo -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (canto.getGrupo_id() == null || !canto.getGrupo_id().equals(grupoActivo)) {
                new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                        .setTitle("Canto de otro grupo")
                        .setMessage("Este canto pertenece a otro grupo y no puede editarse directamente.\n\n¿Quieres copiarlo a tu repertorio para adaptarlo a tu gusto (letra, tonos, momentos, tiempos)?")
                        .setPositiveButton(R.string.copiar_a_mi_repertorio, (dialog, which) -> copiarCantoAMiRepertorio())
                        .setNegativeButton(R.string.cancelar, null)
                        .show();
                return;
            }

            if (!tonosQuitados && letra != null) {
                canto.setLetra(letra);
            }
            Intent i = new Intent(CantoActivity.this, NuevoCantoActivity.class);
            i.putExtra("tipo", 1);
            i.putExtra("canto", canto);
            if (bandera) {
                i.putExtra("retornarResultado", true);
                editarCantoEsquemaLauncher.launch(i);
                Transiciones.left(this);
            } else {
                startActivity(i);
                Transiciones.left(this);
                finish();
            }
        });
    }

    private void copiarCantoAMiRepertorio() {
        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
        if (usuario == null || FavoritosManager.isGuest()) {
            mostrarDialogoRequiereCuentaParaCopiar();
            return;
        }

        if (canto == null) {
            return;
        }

        GrupoActivoManager.resolveGrupoActivo(this, grupoActivo -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (grupoActivo.isEmpty()) {
                accionPendienteCopiarCanto = true;
                MenuHelper.mostrarDialogoRequiereGrupo(this, gruposViewModel, () -> accionPendienteCopiarCanto = false);
                return;
            }
            abrirEditorCopiaCanto();
        });
    }

    private void abrirEditorCopiaCanto() {
        if (canto == null) {
            return;
        }

        if (!tonosQuitados && letra != null) {
            canto.setLetra(letra);
        }

        Intent i = new Intent(CantoActivity.this, NuevoCantoActivity.class);
        i.putExtra("tipo", 2);
        i.putExtra("canto", canto);
        startActivity(i);
        Transiciones.left(this);
    }

    private void mostrarDialogoRequiereCuentaParaCopiar() {
        new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                .setTitle("Inicia sesión para copiar")
                .setMessage("Para guardar una copia de este canto en tu repertorio y editar su letra o tonos a tu gusto necesitas iniciar sesión o crear una cuenta gratuita.")
                .setPositiveButton("Iniciar sesión", (dialog, which) -> {
                    Intent i = new Intent(CantoActivity.this, LoginActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                    Transiciones.fade(this);
                    finish();
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void eliminarCanto() {
        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();

        if (usuario == null) {
            Toast.makeText(CantoActivity.this, getString(R.string.msg_no_usuario), Toast.LENGTH_SHORT).show();
            return;
        }

        String grupoId = canto != null && canto.getGrupo_id() != null && !canto.getGrupo_id().trim().isEmpty()
                ? canto.getGrupo_id().trim()
                : GrupoActivoManager.getCached(this);
        if (grupoId == null || grupoId.isEmpty()) {
            Toast.makeText(this, "Error al identificar el grupo del canto", Toast.LENGTH_SHORT).show();
            return;
        }

        gruposViewModel.verificarEsAdmin(grupoId, usuario.getUid(), new GruposRepository.AdminCheckCallback() {
            @Override
            public void onResult(boolean esAdmin) {
                if (isFinishing() || isDestroyed()) return;
                if (esAdmin) {
                    mostrarConfirmacionEliminarCanto();
                } else {
                    Toast.makeText(CantoActivity.this, getString(R.string.msg_no_permisos), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(CantoActivity.this, message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void mostrarConfirmacionEliminarCanto() {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog);
        builder.setTitle("Eliminar canto");
        builder.setMessage(getString(R.string.msg_eliminar_canto));
        builder.setPositiveButton(getString(R.string.eliminar), (dialog, which) -> {
            if (canto == null) return;
            if (canto.getGrupo_id() == null || canto.getGrupo_id().trim().isEmpty()) {
                canto.setGrupo_id(GrupoActivoManager.getCached(this));
            }
            FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
            cantosViewModel.deleteCanto(canto, usuario != null ? usuario.getUid() : "");
        });
        builder.setNegativeButton(getString(R.string.cancelar), (dialog, which) -> dialog.dismiss());
        builder.show();
    }

    private void mostrarDialogoTamanoLetra() {
        if (ValorTexto == 0) {
            ValorTexto = TAM_LETRA_DEFAULT;
        }

        View dialogView = getLayoutInflater().inflate(R.layout.dialog_tamano_letra, null);
        TextView tvEstado = dialogView.findViewById(R.id.tvEstadoTamanoLetra);
        MaterialButton btnReducir = dialogView.findViewById(R.id.btnReducirLetra);
        MaterialButton btnAumentar = dialogView.findViewById(R.id.btnAumentarLetra);

        tvEstado.setText("Tamaño actual: " + ValorTexto + " sp");

        AlertDialog dialog = new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                .setTitle(R.string.tamano_letra)
                .setView(dialogView)
                .setPositiveButton(R.string.listo, (d, which) -> d.dismiss())
                .create();

        btnReducir.setOnClickListener(v -> {
            disminuirLetra();
            tvEstado.setText("Tamaño actual: " + ValorTexto + " sp");
        });

        btnAumentar.setOnClickListener(v -> {
            aumentarLetra();
            tvEstado.setText("Tamaño actual: " + ValorTexto + " sp");
        });

        dialog.show();
    }

    private void aplicarTamanoLetra(int sizeSp) {
        if (eLetra != null) eLetra.setTextSize(sizeSp);
        if (chordProView != null) chordProView.setTextSizeSp(sizeSp);
    }

    private void aumentarLetra() {
        if (ValorTexto == 0) {
            ValorTexto = TAM_LETRA_DEFAULT;
        }
        if (ValorTexto < TAM_LETRA_MAX) {
            ValorTexto += 1;
            currentTextSize = ValorTexto;
            aplicarTamanoLetra(ValorTexto);
            guardarTamanoLetra();
        }
    }

    private void disminuirLetra() {
        if (ValorTexto == 0) {
            ValorTexto = TAM_LETRA_DEFAULT;
        }
        if (ValorTexto > TAM_LETRA_MIN) {
            ValorTexto -= 1;
            currentTextSize = ValorTexto;
            aplicarTamanoLetra(ValorTexto);
            guardarTamanoLetra();
        }
    }

    private void guardarTamanoLetra() {
        if (ValorTexto >= TAM_LETRA_MIN && ValorTexto <= TAM_LETRA_MAX) {
            getSharedPreferences(PREFS_CANTO, MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_TAM_LETRA, ValorTexto)
                    .apply();
        }
    }

    private void quitarTonos(MenuItem item) {
        tonosQuitados = !tonosQuitados;
        item.setTitle(tonosQuitados ? R.string.ver_tonos : R.string.quitar_tonos);
        mostrarLetraFormateada();
    }



    private void mostrarDialogoTransportarRapido() {
        TransportadorTonos.mostrarDialogoRapido(this, new TransportadorTonos.Callback() {
            @Override
            public String getTonoActual() {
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
        if (tonosQuitados) {
            tonosQuitados = false;
            invalidateOptionsMenu();
            if (canto != null && canto.getLetra() != null) {
                letra = canto.getLetra();
            }
        }
        if (letra == null && canto != null) {
            letra = canto.getLetra();
        }
        if (letra == null) return;

        letra = TransportadorTonos.transponerTexto(letra, subir);
        if (canto != null) {
            canto.setLetra(letra);
            if (canto.getTono() != null && !canto.getTono().trim().isEmpty()) {
                String nuevoTono = TransportadorTonos.transponerTonoSimple(canto.getTono(), subir);
                canto.setTono(nuevoTono);
                if (tvCantoTono != null) {
                    tvCantoTono.setVisibility(View.VISIBLE);
                    tvCantoTono.setText("Tono transpuesto: " + nuevoTono);
                }
            }
        }
        mostrarLetraFormateada();
    }

    private void mostrarDialogoTransportar() {
        String tonoActual = canto != null ? canto.getTono() : null;
        String letraActual = canto != null ? canto.getLetra() : letra;

        TransportadorTonos.mostrarDialogoAvanzado(this, tonoActual, letraActual, (origen, destino, nuevoTono) -> {
            String baseLetra = canto != null && canto.getLetra() != null ? canto.getLetra() : letra;
            letra = TransportadorTonos.transponerEntreTonos(baseLetra, origen, destino);
            if (tonosQuitados) {
                tonosQuitados = false;
                invalidateOptionsMenu();
            }
            if (canto != null) {
                canto.setTono(nuevoTono);
                canto.setLetra(letra);
            }
            mostrarLetraFormateada();
            if (tvCantoTono != null) {
                tvCantoTono.setVisibility(View.VISIBLE);
                tvCantoTono.setText("Tono transpuesto: " + nuevoTono);
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        guardarTamanoLetra();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pdfExecutor.shutdownNow();
    }
}