package com.pacosotelo.coro.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import android.content.SharedPreferences;
import androidx.appcompat.app.AppCompatDelegate;

import com.google.android.gms.tasks.Task;
import com.google.android.material.navigation.NavigationView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.app.ActivityCompat;
import androidx.navigation.NavController;
import androidx.navigation.NavGraph;
import androidx.navigation.Navigation;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.play.core.review.ReviewInfo;
import com.google.android.play.core.review.ReviewManager;
import com.google.android.play.core.review.ReviewManagerFactory;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.databinding.ActivityMenuLateralBinding;
import com.pacosotelo.coro.modelos.Usuario;
import com.pacosotelo.coro.tools.Constantes;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.FavoritosManager;
import com.pacosotelo.coro.tools.MenuHelper;
import com.pacosotelo.coro.tools.Transiciones;
import com.squareup.picasso.Picasso;
import java.io.ByteArrayOutputStream;
import de.hdodenhof.circleimageview.CircleImageView;
import androidx.lifecycle.ViewModelProvider;
import com.pacosotelo.coro.viewmodel.GruposViewModel;

public class MenuLateralActivity extends AppCompatActivity {

    private AppBarConfiguration mAppBarConfiguration;
    private CircleImageView civFoto;
    private Usuario usuario;
    private GruposViewModel gruposViewModel;
    private NavController navController;
    private NavigationView navigationView;

    @SuppressLint("NonConstantResourceId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableForDarkBars(this);

        ActivityMenuLateralBinding binding = ActivityMenuLateralBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.appBarMenuLateral.toolbar);

        DrawerLayout drawer = binding.drawerLayout;
        navigationView = binding.navView;
        EdgeToEdgeHelper.applyDrawerInsets(
                drawer,
                findViewById(R.id.appBarLayout),
                findViewById(R.id.content_menu_lateral),
                navigationView
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            usuario = this.getIntent().getSerializableExtra("usuario", Usuario.class);
        } else {
            usuario = (Usuario) this.getIntent().getSerializableExtra("usuario");
        }

        final boolean isGuest = getIntent().getBooleanExtra("guest", false) || usuario == null || FavoritosManager.isGuest();

        mAppBarConfiguration = new AppBarConfiguration.Builder(
                R.id.nav_listaCantos, R.id.nav_listaTodosCantos, R.id.nav_favoritos, R.id.nav_listaGrupos, R.id.nav_listaEsquemas, R.id.nav_afinador)
                .setOpenableLayout(drawer)
                .build();
        navController = Navigation.findNavController(this, R.id.nav_host_fragment_content_menu_lateral);
        if (isGuest) {
            NavGraph navGraph = navController.getNavInflater().inflate(R.navigation.mobile_navigation);
            navGraph.setStartDestination(R.id.nav_listaTodosCantos);
            navController.setGraph(navGraph);
        }
        NavigationUI.setupActionBarWithNavController(this, navController, mAppBarConfiguration);
        NavigationUI.setupWithNavController(navigationView, navController);
        configureGuestDrawerIndicators(isGuest);
        if (navController.getCurrentDestination() != null) {
            markSelectedDrawerItem(navController.getCurrentDestination().getId());
        }

        // Listener manual para forzar la selección del menu lateral al presionar
        navigationView.setNavigationItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (isGuest
                    && itemId != R.id.nav_listaTodosCantos
                    && itemId != R.id.nav_favoritos
                    && itemId != R.id.nav_afinador) {
                drawer.closeDrawers();
                mostrarDialogoRequiereCuenta();
                return false;
            }
            boolean handled = NavigationUI.onNavDestinationSelected(item, navController);
            if (handled) {
                markSelectedDrawerItem(itemId);
                drawer.closeDrawers();
            }
            return handled;
        });

        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            markSelectedDrawerItem(destination.getId());
        });


        View header = navigationView.getHeaderView(0);
        header.findViewById(R.id.header_title);
        TextView tvNameUser = header.findViewById(R.id.tvUser);
        TextView tvEmailUser = header.findViewById(R.id.tvEmailUser);
        civFoto = header.findViewById(R.id.civPhotoUser);

        gruposViewModel = new ViewModelProvider(this).get(GruposViewModel.class);

        gruposViewModel.getPhotoUploadSuccess().observe(this, photoUrl -> {
            if (photoUrl != null && !photoUrl.isEmpty()) {
                Picasso.get().load(photoUrl).into(civFoto);
                Toast.makeText(this, "Se ha subido la imagen", Toast.LENGTH_SHORT).show();
            }
        });

        gruposViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
            }
        });

        if (!isGuest && usuario != null) {
            Constantes.usuario = usuario;

            tvNameUser.setText(usuario.getNombre());
            tvEmailUser.setText(usuario.getEmail());

            String foto = usuario.getFoto();
            if(foto != null && !foto.isEmpty()) Picasso.get().load(foto).into(civFoto);
        } else {
            Constantes.usuario = null;
            Constantes.GRUPO_SELECCIONADO = "";
            usuario = new Usuario();
            tvNameUser.setText("Invitado");
            tvEmailUser.setText("Modo público • Toca para iniciar sesión");
            header.setOnClickListener(v -> irALogin());
            civFoto.setOnClickListener(v -> irALogin());
        }

        checkInAppReview();
    }

    private void checkInAppReview() {
        SharedPreferences prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
        int launchCount = prefs.getInt("launch_count", 0) + 1;
        prefs.edit().putInt("launch_count", launchCount).apply();

        // Mostrar el review a la quinta vez que abre la app
        if (launchCount == 5) {
            ReviewManager manager = ReviewManagerFactory.create(this);
            Task<ReviewInfo> request = manager.requestReviewFlow();
            request.addOnCompleteListener(task -> {
                if (task.isSuccessful()) {
                    ReviewInfo reviewInfo = task.getResult();
                    Task<Void> flow = manager.launchReviewFlow(this, reviewInfo);
                    flow.addOnCompleteListener(task2 -> {
                        // El flujo ha terminado. Google Play decide si lo mostró o no.
                    });
                }
            });
        }
    }

    private void toggleTheme() {
        MenuHelper.toggleTheme(this);
    }

    private void irALogin() {
        Intent i = new Intent(this, LoginActivity.class);
        startActivity(i);
        Transiciones.fade(this);
        finish();
    }

    private void mostrarDialogoRequiereCuenta() {
        new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                .setTitle("Inicia sesión para continuar")
                .setMessage("Para acceder a tus cantos, esquemas y grupos necesitas iniciar sesión o crear una cuenta gratuita.")
                .setPositiveButton("Iniciar sesión", (dialog, which) -> irALogin())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void configureGuestDrawerIndicators(boolean isGuest) {
        if (!isGuest || navigationView == null) return;
        Menu menu = navigationView.getMenu();

        MenuItem secCuenta = menu.findItem(R.id.nav_section_cuenta);
        if (secCuenta != null) {
            secCuenta.setTitle("Mi cuenta · Requiere sesión");
        }

        MenuItem secPublico = menu.findItem(R.id.nav_section_publico);
        if (secPublico != null) {
            secPublico.setTitle("Acceso público");
        }

        int[] lockedIds = {
                R.id.nav_listaCantos,
                R.id.nav_listaEsquemas,
                R.id.nav_listaGrupos
        };
        for (int id : lockedIds) {
            MenuItem item = menu.findItem(id);
            if (item != null) {
                item.setActionView(R.layout.nav_item_lock);
                item.setCheckable(false);
            }
        }
    }

    private void markSelectedDrawerItem(int destinationId) {
        if (navigationView == null) return;
        Menu menu = navigationView.getMenu();
        for (int i = 0; i < menu.size(); i++) {
            MenuItem topItem = menu.getItem(i);
            if (topItem.hasSubMenu() && topItem.getSubMenu() != null) {
                Menu subMenu = topItem.getSubMenu();
                for (int j = 0; j < subMenu.size(); j++) {
                    MenuItem subItem = subMenu.getItem(j);
                    if (subItem.isCheckable()) {
                        subItem.setChecked(subItem.getItemId() == destinationId);
                    }
                }
            } else if (topItem.isCheckable()) {
                topItem.setChecked(topItem.getItemId() == destinationId);
            }
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main_toolbar, menu);
        MenuItem themeItem = menu.findItem(R.id.action_toggle_theme);
        SharedPreferences pref = getSharedPreferences("theme_pref", MODE_PRIVATE);
        boolean isDark = pref.getBoolean("is_dark_mode", false);
        if (themeItem != null) {
            themeItem.setIcon(isDark ? R.drawable.ic_light_mode : R.drawable.ic_night_mode);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_toggle_theme) {
            toggleTheme();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onSupportNavigateUp() {
        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_content_menu_lateral);
        return NavigationUI.navigateUp(navController, mAppBarConfiguration)
                || super.onSupportNavigateUp();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        if (requestCode == 2){
            if (permissions.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED){
                abrirCamara();
            }else{
                Toast.makeText(this, "No se pudo acceder a la camara: permiso denegado", Toast.LENGTH_SHORT).show();
            }
        }
        if (requestCode == 1){
            if (permissions.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED){
                abrirGaleria();
            }else{
                Toast.makeText(this, "No se pudo acceder a la galeria: permiso denegado", Toast.LENGTH_SHORT).show();
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void foto() {
        final PopupMenu popupMenu = new PopupMenu(new ContextThemeWrapper(MenuLateralActivity.this, R.style.CustomPopupMenuStyle), civFoto);
        popupMenu.getMenuInflater().inflate(R.menu.menu_foto, popupMenu.getMenu());
        popupMenu.setOnMenuItemClickListener(menuItem -> {
            switch (menuItem.getItemId()) {
                case R.id.agregar_foto:
                    if(ActivityCompat.checkSelfPermission(MenuLateralActivity.this, Manifest.permission.READ_EXTERNAL_STORAGE)
                            == PackageManager.PERMISSION_GRANTED){
                        abrirGaleria();
                    }else{
                        ActivityCompat.requestPermissions(MenuLateralActivity.this, new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
                    }
                    return true;
                case R.id.tomar_foto:
                    if(ActivityCompat.checkSelfPermission(MenuLateralActivity.this, Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED){
                        abrirCamara();
                    }else{
                        ActivityCompat.requestPermissions(MenuLateralActivity.this, new String[]{Manifest.permission.CAMERA}, 2);
                    }
                    return true;
                default:
                    return false;
            }
        });
        popupMenu.show();
    }

    private void subirImagen(Uri FileUri){
        if (usuario != null && usuario.getUid() != null) {
            gruposViewModel.uploadUserPhoto(usuario, FileUri);
        }
    }

    public Uri getImageUri(Context inContext, Bitmap inImage) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        inImage.compress(Bitmap.CompressFormat.JPEG, 100, bytes);
        String path = MediaStore.Images.Media.insertImage(inContext.getContentResolver(), inImage, "Title", null);
        return Uri.parse(path);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        if (requestCode == 2){
            if (resultCode == Activity.RESULT_OK){
                assert data != null;
                Bitmap bitmap = (Bitmap) data.getExtras().get("data");
                civFoto.setImageBitmap(bitmap);
                subirImagen(getImageUri(this,bitmap));
            }
        }
        if (requestCode == 1){
            if (resultCode == Activity.RESULT_OK){
                assert data != null;
                Uri path = data.getData();
                civFoto.setImageURI(path);
                subirImagen(path);
            }
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @SuppressLint("QueryPermissionsNeeded")
    private void abrirCamara(){
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if(intent.resolveActivity(getPackageManager()) != null) {
            startActivityForResult(intent, 2);
        }
    }

    @SuppressLint("IntentReset")
    private void abrirGaleria(){
        @SuppressLint("IntentReset") Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/");
        startActivityForResult(Intent.createChooser(intent,"Seleccione la Aplicación"), 1);
    }
}