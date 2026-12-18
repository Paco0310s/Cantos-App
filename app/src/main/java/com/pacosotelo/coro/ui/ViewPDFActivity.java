package com.pacosotelo.coro.ui;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Toast;

import com.pacosotelo.coro.R;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.Transiciones;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ViewPDFActivity extends AppCompatActivity {

    private static final String TAG = "ViewPDFActivity";

    private RecyclerView rvPdfPages;
    private File file;
    private ProgressBar pbPdfCargando;
    private final List<Bitmap> pageBitmaps = new ArrayList<>();
    private final ExecutorService pdfExecutor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        EdgeToEdgeHelper.enableForDarkToolbar(this);
        setContentView(R.layout.activity_viewpdf);
        EdgeToEdgeHelper.applyToolbarInsets(this, R.id.appBarLayout, false);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                regresar();
            }
        });

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setTitle("Visor PDF");
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        rvPdfPages = findViewById(R.id.rvPdfPages);
        pbPdfCargando = findViewById(R.id.pbPdfCargando);

        rvPdfPages.setLayoutManager(new LinearLayoutManager(this));
        PdfPagesAdapter adapter = new PdfPagesAdapter(pageBitmaps);
        rvPdfPages.setAdapter(adapter);

        Bundle bundle = getIntent().getExtras();
        String path = bundle != null ? bundle.getString("path", "") : "";
        if (path == null || path.trim().isEmpty()) {
            Toast.makeText(this, "No se encontró el archivo", Toast.LENGTH_SHORT).show();
            regresar();
            return;
        }

        file = new File(path);
        if (file.exists()) {
            if (actionBar != null) {
                actionBar.setTitle(file.getName().replace(".pdf", ""));
            }
            cargarPdfNativo(file, adapter);
        } else {
            Toast.makeText(this, "No se encontró el archivo", Toast.LENGTH_SHORT).show();
            regresar();
        }
    }

    private void cargarPdfNativo(File pdfFile, PdfPagesAdapter adapter) {
        pbPdfCargando.setVisibility(View.VISIBLE);
        pdfExecutor.execute(() -> {
            List<Bitmap> rendered = new ArrayList<>();
            try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(pfd)) {
                int pageCount = renderer.getPageCount();
                for (int i = 0; i < pageCount; i++) {
                    if (Thread.currentThread().isInterrupted() || isFinishing() || isDestroyed()) {
                        reciclarBitmaps(rendered);
                        return;
                    }
                    try (PdfRenderer.Page page = renderer.openPage(i)) {
                        int targetWidth = Math.max(1, page.getWidth() * 2);
                        int targetHeight = Math.max(1, page.getHeight() * 2);
                        if (targetWidth > 1600) {
                            float ratio = 1600f / targetWidth;
                            targetWidth = 1600;
                            targetHeight = Math.max(1, Math.round(targetHeight * ratio));
                        }
                        Bitmap bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
                        Canvas canvas = new Canvas(bitmap);
                        canvas.drawColor(Color.WHITE);
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        rendered.add(bitmap);
                    }
                }
            } catch (Exception | OutOfMemoryError e) {
                reciclarBitmaps(rendered);
                Log.e(TAG, "Error renderizando PDF", e);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        pbPdfCargando.setVisibility(View.GONE);
                        Toast.makeText(this, "Error al cargar el PDF", Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    reciclarBitmaps(rendered);
                    return;
                }
                pbPdfCargando.setVisibility(View.GONE);
                reciclarBitmaps(pageBitmaps);
                pageBitmaps.addAll(rendered);
                adapter.notifyDataSetChanged();
            });
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_pdf, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_share_pdf) {
            compartirPdf();
            return true;
        } else if (item.getItemId() == android.R.id.home) {
            regresar();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void compartirPdf() {
        if (file == null || !file.exists()) {
            Toast.makeText(this, "Archivo no disponible", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            Uri pdfUri = FileProvider.getUriForFile(
                    this,
                    getApplicationContext().getPackageName() + ".provider",
                    file);

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("application/pdf");
            shareIntent.putExtra(Intent.EXTRA_STREAM, pdfUri);
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Compartir Canto: " + file.getName().replace(".pdf", ""));
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            startActivity(Intent.createChooser(shareIntent, "Compartir PDF vía..."));
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo compartir el archivo.", Toast.LENGTH_SHORT).show();
            Log.e(TAG, "Error compartiendo PDF", e);
        }
    }

    private void regresar() {
        finish();
        Transiciones.right(this);
    }

    private static void reciclarBitmaps(List<Bitmap> bitmaps) {
        for (Bitmap bitmap : bitmaps) {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
        bitmaps.clear();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pdfExecutor.shutdownNow();
        reciclarBitmaps(pageBitmaps);
    }

    private static class PdfPagesAdapter extends RecyclerView.Adapter<PdfPagesAdapter.PageViewHolder> {
        private final List<Bitmap> pages;

        PdfPagesAdapter(List<Bitmap> pages) {
            this.pages = pages;
        }

        @NonNull
        @Override
        public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ImageView imageView = new ImageView(parent.getContext());
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            int marginBottom = (int) (10 * parent.getResources().getDisplayMetrics().density);
            params.setMargins(0, 0, 0, marginBottom);
            imageView.setLayoutParams(params);
            imageView.setAdjustViewBounds(true);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setBackgroundColor(Color.WHITE);
            return new PageViewHolder(imageView);
        }

        @Override
        public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
            holder.imageView.setImageBitmap(pages.get(position));
        }

        @Override
        public int getItemCount() {
            return pages.size();
        }

        static class PageViewHolder extends RecyclerView.ViewHolder {
            final ImageView imageView;

            PageViewHolder(@NonNull ImageView imageView) {
                super(imageView);
                this.imageView = imageView;
            }
        }
    }
}
