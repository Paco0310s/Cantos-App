package com.pacosotelo.coro.ui;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.ActivityCompat;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.style.ClickableSpan;
import android.util.Log;
import android.view.GestureDetector;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.animation.DecelerateInterpolator;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import androidx.lifecycle.ViewModelProvider;
import com.pacosotelo.coro.tools.MenuHelper;
import com.pacosotelo.coro.viewmodel.CantosViewModel;
import com.pacosotelo.coro.viewmodel.GruposViewModel;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Esquema;
import com.pacosotelo.coro.tools.Constantes;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.FavoritosManager;
import com.pacosotelo.coro.tools.Transiciones;
import com.pacosotelo.coro.tools.TemplatePDF;
import com.pacosotelo.coro.tools.TransportadorTonos;
import com.pacosotelo.coro.modelos.Canto;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class CantoActivity extends AppCompatActivity {
    private static final Pattern PATTERN_CHORD = Pattern.compile("'([^']+)'");
    private static final Pattern PATTERN_DIRECTIVE = Pattern.compile("\\b(INTRO|CORO|ESTROFA|PUENTE|OUTRO|FINAL|SOLO|INTERLUDIO|VIOLIN|VIOLÍN|GUITARRA|MANDOLINA|FLAUTA|PIANO|TROMPETA|TONO|TONOS|BIS|\\d+\\s*VECES|\\d+X)\\b|[\\[\\(][^\\]\\)]+[\\]\\)]");

    private final ExecutorService pdfExecutor = Executors.newSingleThreadExecutor();
    private EditText eLetra;
    private TextView tvCantoNombre, tvCantoAutor, tvCantoTono, tvCantoMomentos, tvCantoTiempos;
    private ScrollView scrollCanto;
    private View cardCanto;
    private View appBarView;
    private String letra;
    private final int tamLetra = 16;
    private int ValorTexto = 0;
    private float currentTextSize = 0f;
    private ScaleGestureDetector scaleGestureDetector;
    private GestureDetector swipeGestureDetector;
    private boolean wasMultiTouch = false;
    private boolean touchStartedInContent = false;
    private final float MIN_TEXT_SIZE = 10f;
    private final float MAX_TEXT_SIZE = 72f;
    private boolean isScaling = false;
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

    Map<String, String> tonosArriba;
    Map<String, String> tonosAbajo;

    private final String[] extras = {"","m","7","m7"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableForDarkToolbar(this);
        setContentView(R.layout.activity_canto);
        EdgeToEdgeHelper.applyToolbarInsets(this, R.id.appBarLayout, true);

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
        tvCantoNombre = findViewById(R.id.tvCantoNombre);
        tvCantoAutor = findViewById(R.id.tvCantoAutor);
        tvCantoTono = findViewById(R.id.tvCantoTono);
        tvCantoMomentos = findViewById(R.id.tvCantoMomentos);
        tvCantoTiempos = findViewById(R.id.tvCantoTiempos);
        scrollCanto = findViewById(R.id.scrollCanto);
        cardCanto = findViewById(R.id.cardCanto);
        appBarView = findViewById(R.id.app_bar);

        // Initialize pinch-to-zoom detector and touch handling for the lyric EditText
        scaleGestureDetector = new ScaleGestureDetector(this, new ScaleListener());
        eLetra.setOnTouchListener((v, event) -> {
            scaleGestureDetector.onTouchEvent(event);

            if (event.getPointerCount() > 1 || isScaling) {
                if (v.getParent() != null) {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    v.performClick();
                }
                return true;
            }
            return false;
        });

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
                if (accionPendienteCopiarCanto
                        && Constantes.GRUPO_SELECCIONADO != null
                        && !Constantes.GRUPO_SELECCIONADO.trim().isEmpty()) {
                    accionPendienteCopiarCanto = false;
                    abrirEditorCopiaCanto();
                }
            }
        });

        bandera = this.getIntent().getBooleanExtra("bandera", false);

        tonosArriba = new HashMap<>();
        tonosAbajo = new HashMap<>();

        for (String extra: extras) {

            tonosArriba.put("DO" + extra, "DO#" + extra);
            tonosArriba.put("DO#" + extra, "RE" + extra);
            tonosArriba.put("REb" + extra, "RE" + extra);
            tonosArriba.put("RE" + extra, "MIb" + extra);
            tonosArriba.put("RE#" + extra, "MI" + extra);
            tonosArriba.put("MIb" + extra, "MI" + extra);
            tonosArriba.put("MI" + extra, "FA" + extra);
            tonosArriba.put("FA" + extra, "FA#" + extra);
            tonosArriba.put("FA#" + extra, "SOL" + extra);
            tonosArriba.put("SOLb" + extra, "SOL" + extra);
            tonosArriba.put("SOL" + extra, "SOL#" + extra);
            tonosArriba.put("SOL#" + extra, "LA" + extra);
            tonosArriba.put("LAb" + extra, "LA" + extra);
            tonosArriba.put("LA" + extra, "SIb" + extra);
            tonosArriba.put("LA#" + extra, "SI" + extra);
            tonosArriba.put("SIb" + extra, "SI" + extra);
            tonosArriba.put("SI" + extra, "DO" + extra);

            tonosAbajo.put("DO" + extra, "SI" + extra);
            tonosAbajo.put("DO#" + extra, "DO" + extra);
            tonosAbajo.put("REb" + extra, "DO" + extra);
            tonosAbajo.put("RE" + extra, "DO#" + extra);
            tonosAbajo.put("RE#" + extra, "RE" + extra);
            tonosAbajo.put("MIb" + extra, "RE" + extra);
            tonosAbajo.put("MI" + extra, "MIb" + extra);
            tonosAbajo.put("FA" + extra, "MI" + extra);
            tonosAbajo.put("FA#" + extra, "FA" + extra);
            tonosAbajo.put("SOLb" + extra, "FA" + extra);
            tonosAbajo.put("SOL" + extra, "FA#" + extra);
            tonosAbajo.put("SOL#" + extra, "SOL" + extra);
            tonosAbajo.put("LAb" + extra, "SOL" + extra);
            tonosAbajo.put("LA" + extra, "SOL#" + extra);
            tonosAbajo.put("LA#" + extra, "LA" + extra);
            tonosAbajo.put("SIb" + extra, "LA" + extra);
            tonosAbajo.put("SI" + extra, "SIb" + extra);
        }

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

            indice = new AtomicInteger();

            indice.set(this.getIntent().getIntExtra("indice", 0));

            swipeGestureDetector = new GestureDetector(this, new SwipeGestureListener());

            verificar(indice.get());

            bAtras.setOnClickListener(view -> irAlCantoAnterior());

            bSiguiente.setOnClickListener(view -> irAlSiguienteCanto());
        } else {
            inicializarFirebase();
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (bandera && swipeGestureDetector != null && listaCantos != null && listaCantos.size() > 1) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                wasMultiTouch = false;
                touchStartedInContent = (appBarView == null || ev.getY() >= appBarView.getBottom());
            }
            if (ev.getPointerCount() > 1 || isScaling) {
                wasMultiTouch = true;
            }
            if (touchStartedInContent && !wasMultiTouch) {
                boolean swipeHandled = swipeGestureDetector.onTouchEvent(ev);
                if (swipeHandled && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                    MotionEvent cancelEvent = MotionEvent.obtain(ev);
                    cancelEvent.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancelEvent);
                    cancelEvent.recycle();
                    return true;
                }
            }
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

        if(indice == 0) {
            bAtras.setVisibility(View.INVISIBLE);
        } else {
            bAtras.setVisibility(View.VISIBLE);
        }

        if(indice >= listaCantos.size() - 1) {
            bSiguiente.setVisibility(View.INVISIBLE);
        } else {
            bSiguiente.setVisibility(View.VISIBLE);
        }

        canto = listaCantos.get(indice);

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
            if(bandera) {
                Intent intent = new Intent(this, ModCantoEsquemaActivity.class);
                intent.putExtra("canto", canto); // Usar el objeto 'canto' activo en lugar de depender del índice sobre la lista original
                intent.putExtra("esquema", esquema);
                intent.putExtra("indice", indice != null ? indice.get() : 0);

                this.startActivity(intent);
                Transiciones.left(this);
            } else {
                modificarCanto();
            }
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

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        if (requestCode == 1){
            if (permissions.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED){
                crearPDF();
            }else{
                Toast.makeText(this, getString(R.string.msg_permiso_denegado), Toast.LENGTH_SHORT).show();
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void inicializarFirebase() {
        if (canto != null) {
            barra();
            letra();
            actualizarEstadoFavorito();
            if (tonosQuitados) {
                quitarTonos();
            }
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
                tvCantoMomentos.setText(String.join(", ", canto.getMomentos()));
            } else {
                tvCantoMomentos.setVisibility(View.GONE);
            }
        }

        if (tvCantoTiempos != null) {
            if (canto.getTiempos() != null && !canto.getTiempos().isEmpty()) {
                tvCantoTiempos.setVisibility(View.VISIBLE);
                tvCantoTiempos.setText(String.join(", ", canto.getTiempos()));
            } else {
                tvCantoTiempos.setVisibility(View.GONE);
            }
        }

        mostrarLetraFormateada();
    }

    private void mostrarLetraFormateada() {
        if (letra == null) {
            eLetra.setText("");
            return;
        }

        if (tonosQuitados) {
            eLetra.setText(letra);
            return;
        }

        String letraSinComillas = letra.replace("'", "");
        SpannableString spannable = new SpannableString(letraSinComillas);

        int chordColor = ContextCompat.getColor(this, R.color.chord_highlight_color);
        Matcher m = PATTERN_CHORD.matcher(letra);
        int offset = 0;

        while (m.find()) {
            int originalStart = m.start();
            int originalEnd = m.end();

            int cleanStart = originalStart - offset;
            int cleanEnd = originalEnd - offset - 2;
            offset += 2;

            if (cleanStart >= 0 && cleanEnd <= spannable.length() && cleanStart < cleanEnd) {
                spannable.setSpan(new ForegroundColorSpan(chordColor), cleanStart, cleanEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new StyleSpan(Typeface.BOLD), cleanStart, cleanEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        // Resaltar señas y anotaciones musicales sólo si están en MAYÚSCULAS (INTRO, CORO, VIOLIN, GUITARRA, MANDOLINA, TONO, 2 VECES, etc.)
        int directiveColor = ContextCompat.getColor(this, R.color.directive_highlight_color);
        Matcher mDirective = PATTERN_DIRECTIVE.matcher(letraSinComillas);

        while (mDirective.find()) {
            int start = mDirective.start();
            int end = mDirective.end();
            if (start >= 0 && end <= spannable.length()) {
                spannable.setSpan(new ForegroundColorSpan(directiveColor), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new StyleSpan(Typeface.BOLD_ITALIC), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        eLetra.setText(spannable);

        if (ValorTexto == 0){
            ValorTexto = tamLetra;
            eLetra.setTextSize(ValorTexto);
            currentTextSize = ValorTexto;
        }
        if (currentTextSize == 0f) {
            currentTextSize = (ValorTexto == 0) ? tamLetra : ValorTexto;
        }
    }

    private ClickableSpan spanTono() {
        return new ClickableSpan() {
            @Override
            public void onClick(@NonNull View view) {
                Toast.makeText(CantoActivity.this, getString(R.string.msg_click), Toast.LENGTH_SHORT).show();
            }
        };
    }

    private void crearPDF() {
        if (canto == null) return;
        final String nombre = canto.getNombre() != null ? canto.getNombre() : "Canto";
        final String autor = canto.getAutor() != null ? canto.getAutor().trim() : "";
        String tonoMostrar = "";
        if (tvCantoTono != null && tvCantoTono.getVisibility() == View.VISIBLE && tvCantoTono.getText() != null) {
            tonoMostrar = tvCantoTono.getText().toString().trim();
        } else if (canto.getTono() != null && !canto.getTono().trim().isEmpty()) {
            tonoMostrar = "Tono: " + canto.getTono().trim();
        }
        final String tono = tonoMostrar;
        final String texto;
        if (tonosQuitados) {
            texto = (eLetra != null && eLetra.getText() != null) ? eLetra.getText().toString() : "";
        } else if (letra != null) {
            texto = letra;
        } else {
            texto = canto.getLetra() != null ? canto.getLetra() : "";
        }

        pdfExecutor.execute(() -> {
            try {
                TemplatePDF templatePDF = new TemplatePDF(CantoActivity.this);
                boolean opened = templatePDF.openDocument(nombre);
                if (!opened) {
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(CantoActivity.this, getString(R.string.msg_error_crear_pdf, "No se pudo abrir el archivo"), Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }
                templatePDF.addMetaData(nombre, "Canto", "Coro");
                templatePDF.addTitles(nombre, autor, tono);
                templatePDF.addParagraph(texto);
                templatePDF.closeDocument();
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        templatePDF.viewPDF();
                        Toast.makeText(CantoActivity.this, getString(R.string.msg_pdf_creado), Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(CantoActivity.this, getString(R.string.msg_error_crear_pdf, e.getMessage()), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    // ...existing onRequestPermissionsResult defined earlier handles permission results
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

        if (canto.getGrupo_id() == null || !canto.getGrupo_id().equals(Constantes.GRUPO_SELECCIONADO)) {
            new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                    .setTitle("Canto de otro grupo")
                    .setMessage("Este canto pertenece a otro grupo y no puede editarse directamente.\n\n¿Quieres copiarlo a tu repertorio para adaptarlo a tu gusto (letra, tonos, momentos, tiempos)?")
                    .setPositiveButton(R.string.copiar_a_mi_repertorio, (dialog, which) -> copiarCantoAMiRepertorio())
                    .setNegativeButton(R.string.cancelar, null)
                    .show();
            return;
        }

//        if (usuario.getUid().equals(canto.getCreado_por()) || usuario.getUid().equals(canto.getModificado_por()) || usuario.getUid().equals("mYW9YLYZPmZdhaSwSS0ONF0EUe53")) {
            canto.setLetra(letra);
            Intent i = new Intent(CantoActivity.this, NuevoCantoActivity.class);
            i.putExtra("tipo", 1);
            i.putExtra("canto", canto);
            startActivity(i);
            Transiciones.left(this);
            finish();
//        } else {
//            Toast.makeText(CantoActivity.this, "Solo el creador o modificador puede editar este canto",
//                    Toast.LENGTH_SHORT).show();
//        }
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

        if (Constantes.GRUPO_SELECCIONADO == null || Constantes.GRUPO_SELECCIONADO.trim().isEmpty()) {
            accionPendienteCopiarCanto = true;
            MenuHelper.mostrarDialogoRequiereGrupo(this, gruposViewModel, () -> accionPendienteCopiarCanto = false);
            return;
        }

        abrirEditorCopiaCanto();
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

        String grupoId = canto != null && canto.getGrupo_id() != null ? canto.getGrupo_id() : Constantes.GRUPO_SELECCIONADO;
        if (grupoId == null || grupoId.isEmpty()) {
            Toast.makeText(this, "Error al identificar el grupo del canto", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseDatabase.getInstance().getReference("grupos")
                .child(grupoId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (isFinishing() || isDestroyed()) return;
                        if (snapshot.exists()) {
                            String adminId = snapshot.child("admin_id").getValue(String.class);
                            boolean esCoAdmin = snapshot.child("admins").hasChild(usuario.getUid());

                            if (usuario.getUid().equals(adminId) || esCoAdmin || adminId == null) {
                                mostrarConfirmacionEliminarCanto();
                            } else {
                                Toast.makeText(CantoActivity.this, getString(R.string.msg_no_permisos), Toast.LENGTH_SHORT).show();
                            }
                        } else {
                            Toast.makeText(CantoActivity.this, getString(R.string.msg_no_permisos), Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(CantoActivity.this, "Error de permisos al verificar administrador", Toast.LENGTH_SHORT).show();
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
                canto.setGrupo_id(Constantes.GRUPO_SELECCIONADO);
            }
            FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
            cantosViewModel.deleteCanto(canto, usuario != null ? usuario.getUid() : "");
        });
        builder.setNegativeButton(getString(R.string.cancelar), (dialog, which) -> dialog.dismiss());
        builder.show();
    }

    private void mostrarDialogoTamanoLetra() {
        if (ValorTexto == 0) {
            ValorTexto = tamLetra;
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

    private void aumentarLetra() {
        if (ValorTexto == 0){
            ValorTexto = tamLetra;
        }
        if (ValorTexto < 30){
            ValorTexto += 1;
            currentTextSize = ValorTexto;
            eLetra.setTextSize(ValorTexto);
        }
    }

    private void disminuirLetra() {
        if (ValorTexto == 0){
            ValorTexto = tamLetra;
        }
        if (ValorTexto > 10){
            ValorTexto -= 1;
            currentTextSize = ValorTexto;
            eLetra.setTextSize(ValorTexto);
        }
    }

    private void quitarTonos(MenuItem item) {
        tonosQuitados = !tonosQuitados;

        if(tonosQuitados) {
            item.setTitle(R.string.ver_tonos);
            quitarTonos();
        } else {
            item.setTitle(R.string.quitar_tonos);
            letra();
        }
    }

    private void quitarTonos() {
        if (letra == null) return;
        String[] palabras = letra.split("'");
        StringBuilder nuevaLetra = new StringBuilder();

        for (String palabra : palabras) {
            if(tonosArriba.get(palabra) == null) {
                nuevaLetra.append(palabra);
            }
        }

        letra = nuevaLetra.toString();
        letra = letra.replace("○", " ");
        letra = letra.replace("|", " ");
        letra = letra.replace("---", "   ");
        letra = letra.replaceAll("(?m)^[ \t]*\r?\n", "");
        eLetra.setText(letra);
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
        String[] tonosDisponibles = {"DO", "DO#", "RE", "MIb", "MI", "FA", "FA#", "SOL", "SOL#", "LA", "SIb", "SI"};

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog);
        builder.setTitle("Transportar a otro tono");

        View dialogView = getLayoutInflater().inflate(R.layout.dialog_transportar, null);
        builder.setView(dialogView);

        TextView tvAviso = dialogView.findViewById(R.id.tvAvisoTono);
        Spinner spinnerOriginal = dialogView.findViewById(R.id.spinnerOriginal);
        Spinner spinnerDestino = dialogView.findViewById(R.id.spinnerDestino);

        ArrayAdapter<String> adapterTonos = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, tonosDisponibles);
        spinnerOriginal.setAdapter(adapterTonos);
        spinnerDestino.setAdapter(adapterTonos);

        String tonoOriginalBruto = "DO";
        if (canto != null && canto.getTono() != null && !canto.getTono().trim().isEmpty()) {
            tonoOriginalBruto = canto.getTono().trim();
        } else {
            String primerAcorde = obtenerPrimerAcorde(canto != null ? canto.getLetra() : "");
            if (primerAcorde != null) {
                tonoOriginalBruto = primerAcorde;
                tvAviso.setVisibility(View.VISIBLE);
                tvAviso.setText("Este canto no tiene tono registrado. Hemos detectado que empieza en '" + primerAcorde + "'. Confirma si es correcto.");
            } else {
                tvAviso.setVisibility(View.VISIBLE);
                tvAviso.setText("Este canto no tiene tono registrado. Elige el tono base manualmente.");
            }
        }

        String tonoOriginal = tonoOriginalBruto.replaceAll("[mM]$", "").replaceAll("7$", "");
        String sufijo = tonoOriginalBruto.substring(tonoOriginal.length());

        int checkedItem = 0;
        for (int i = 0; i < tonosDisponibles.length; i++) {
            if (tonosDisponibles[i].equals(tonoOriginal)) {
                checkedItem = i;
                break;
            }
        }
        spinnerOriginal.setSelection(checkedItem);
        spinnerDestino.setSelection(checkedItem);

        builder.setPositiveButton("Transportar", (dialog, which) -> {
            String tonoOrigenSeleccionado = (String) spinnerOriginal.getSelectedItem();
            String tonoDestinoSeleccionado = (String) spinnerDestino.getSelectedItem();
            
            transportarTonoDirecto(tonoOrigenSeleccionado, tonoDestinoSeleccionado);

            if (tvCantoTono != null) {
                tvCantoTono.setVisibility(View.VISIBLE);
                tvCantoTono.setText("Tono transpuesto: " + tonoDestinoSeleccionado + sufijo);
            }
            dialog.dismiss();
            Toast.makeText(this, "Tono transportado a " + tonoDestinoSeleccionado + sufijo, Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Cancelar", null);
        builder.show();
    }

    private String obtenerPrimerAcorde(String letra) {
        if (letra == null || letra.isEmpty()) return null;
        Matcher matcher = PATTERN_CHORD.matcher(letra);
        if (matcher.find()) {
            String acorde = matcher.group(1);
            if (acorde != null) {
                // Verificar que parezca un acorde musical
                String base = acorde.replaceAll("[mM7b#]", "");
                String[] validos = {"DO", "RE", "MI", "FA", "SOL", "LA", "SI"};
                for (String v : validos) {
                    if (base.startsWith(v)) return acorde;
                }
            }
        }
        return null;
    }

    private void transportarTonoDirecto(String original, String destino) {
        String[] escala = {"DO", "DO#", "RE", "MIb", "MI", "FA", "FA#", "SOL", "SOL#", "LA", "SIb", "SI"};
        int idxOriginal = -1;
        int idxDestino = -1;
        
        for (int i = 0; i < escala.length; i++) {
            if (escala[i].equals(original)) idxOriginal = i;
            if (escala[i].equals(destino)) idxDestino = i;
        }
        
        if (idxOriginal == -1 || idxDestino == -1) {
            letra = canto.getLetra();
            mostrarLetraFormateada();
            return;
        }
        
        // Empezamos con la letra original y la vamos subiendo
        letra = canto.getLetra();
        
        int diferencia = idxDestino - idxOriginal;
        if (diferencia < 0) diferencia += 12;

        for (int i = 0; i < diferencia; i++) {
            subirTonoLogico();
        }
        mostrarLetraFormateada();
        
        // Actualizamos el objeto Canto para que si presiona "Modificar" guarde el nuevo tono en Firebase
        String sufijoOriginal = "";
        if (canto != null && canto.getTono() != null) {
            String t = canto.getTono().trim();
            if (t.endsWith("m") || t.endsWith("M") || t.endsWith("7") || t.endsWith("m7")) {
                sufijoOriginal = t.replaceAll("^[A-Z#b]+", ""); // Extrae todo lo que no sea el tono base
            }
        }
        if (canto != null) {
            canto.setTono(destino + sufijoOriginal);
            canto.setLetra(letra); // También guardamos la nueva letra en el objeto para transportes sucesivos
        }
    }

    private void subirTonoLogico() {
        if (letra == null) return;
        String[] palabras = letra.split("'");
        StringBuilder nuevaLetra = new StringBuilder();

        for (String palabra : palabras) {
            if(tonosArriba.get(palabra) != null) {
                nuevaLetra.append("'").append(tonosArriba.get(palabra)).append("'");
            } else {
                nuevaLetra.append(palabra);
            }
        }
        letra = nuevaLetra.toString();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pdfExecutor.shutdownNow();
    }

    /**
     * Scale gesture listener that updates the EditText text size when the user pinches.
     */
    private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScaleBegin(ScaleGestureDetector detector) {
            isScaling = true;
            return true;
        }

        @Override
        public void onScaleEnd(ScaleGestureDetector detector) {
            isScaling = false;
            super.onScaleEnd(detector);
        }
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            float scaleFactor = detector.getScaleFactor();

            if (currentTextSize == 0f) {
                currentTextSize = (ValorTexto == 0) ? tamLetra : ValorTexto;
            }

            // Apply the relative scale factor to the current text size
            currentTextSize = Math.max(MIN_TEXT_SIZE, Math.min(MAX_TEXT_SIZE, currentTextSize * scaleFactor));

            // Update integer tracking value and the EditText size (in sp)
            ValorTexto = Math.round(currentTextSize);
            eLetra.setTextSize(ValorTexto);

            return true;
        }
    }

    /**
     * Detector de deslizamiento horizontal para navegar entre cantos dentro de un esquema.
     */
    private class SwipeGestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
            if (e1 == null || isScaling || wasMultiTouch) {
                return false;
            }
            float density = getResources().getDisplayMetrics().density;
            float minDistance = 80f * density;
            float minVelocity = 120f * density;

            float diffX = e2.getX() - e1.getX();
            float diffY = e2.getY() - e1.getY();

            if (Math.abs(diffX) > Math.abs(diffY) * 1.5f
                    && Math.abs(diffX) > minDistance
                    && Math.abs(velocityX) > minVelocity) {
                if (diffX < 0) {
                    irAlSiguienteCanto();
                } else {
                    irAlCantoAnterior();
                }
                return true;
            }
            return false;
        }
    }
}