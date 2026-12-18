package com.pacosotelo.coro.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
// import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import android.content.SharedPreferences;

import androidx.activity.result.ActivityResultLauncher;
// import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
// import androidx.core.content.FileProvider;

import com.google.android.gms.tasks.Task;
import com.google.android.material.navigation.NavigationView;
import androidx.annotation.NonNull;
// import androidx.appcompat.view.ContextThemeWrapper;
// import androidx.appcompat.widget.PopupMenu;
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.databinding.ActivityMenuLateralBinding;
import com.pacosotelo.coro.modelos.Usuario;
import com.pacosotelo.coro.tools.Constantes;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.FavoritosManager;
import com.pacosotelo.coro.tools.GrupoActivoManager;
import com.pacosotelo.coro.tools.MenuHelper;
import com.pacosotelo.coro.tools.NotificacionesHelper;
import com.pacosotelo.coro.tools.Transiciones;
import com.squareup.picasso.Picasso;
// import java.io.File;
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

    // Subida de foto de perfil deshabilitada temporalmente
    /*
    private Uri pendingCameraPhotoUri;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhotoLauncher =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    civFoto.setImageURI(uri);
                    subirImagen(uri);
                }
            });

    private final ActivityResultLauncher<Uri> takePictureLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (Boolean.TRUE.equals(success) && pendingCameraPhotoUri != null) {
                    civFoto.setImageURI(pendingCameraPhotoUri);
                    subirImagen(pendingCameraPhotoUri);
                }
            });

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (Boolean.TRUE.equals(isGranted)) {
                    abrirCamara();
                } else {
                    Toast.makeText(this, "No se pudo acceder a la cámara: permiso denegado", Toast.LENGTH_SHORT).show();
                }
            });
    */

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                // El usuario decide si recibe notificaciones push del grupo
            });

    @SuppressLint("NonConstantResourceId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableForDarkBars(this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            usuario = this.getIntent().getSerializableExtra("usuario", Usuario.class);
        } else {
            usuario = (Usuario) this.getIntent().getSerializableExtra("usuario");
        }

        FirebaseUser firebaseUser = FirebaseAuth.getInstance().getCurrentUser();
        final boolean isGuest = getIntent().getBooleanExtra("guest", false) || firebaseUser == null || FavoritosManager.isGuest();

        if (!isGuest) {
            if (usuario == null) {
                usuario = new Usuario();
                usuario.setUid(firebaseUser.getUid());
                usuario.setEmail(firebaseUser.getEmail() != null ? firebaseUser.getEmail() : "");
                usuario.setNombre(firebaseUser.getDisplayName() != null ? firebaseUser.getDisplayName() : "");
            } else if (usuario.getUid() == null || usuario.getUid().trim().isEmpty()) {
                usuario.setUid(firebaseUser.getUid());
            }

            // Restaurar caché antes de inflar fragments; solo usar el Intent en arranque limpio sin caché
            if (savedInstanceState == null && GrupoActivoManager.getCached(this).isEmpty()) {
                GrupoActivoManager.normalizarYSincronizar(this, usuario, false);
            }
            GrupoActivoManager.keepUserSynced(usuario.getUid(), true);
        } else {
            GrupoActivoManager.clear(this);
        }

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

        mAppBarConfiguration = new AppBarConfiguration.Builder(
                R.id.nav_listaCantos, R.id.nav_listaTodosCantos, R.id.nav_favoritos, R.id.nav_listaGrupos, R.id.nav_listaEsquemas, R.id.nav_afinador)
                .setOpenableLayout(drawer)
                .build();
        navController = Navigation.findNavController(this, R.id.nav_host_fragment_content_menu_lateral);
        if (isGuest && savedInstanceState == null) {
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
            if (itemId == R.id.nav_notificacion_general) {
                drawer.closeDrawers();
                NotificacionesHelper.mostrarDialogoEnviar(
                        this,
                        "general",
                        null,
                        "Destinatarios: Todos los usuarios de la app"
                );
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
        TextView tvNameUser = header.findViewById(R.id.tvUser);
        TextView tvEmailUser = header.findViewById(R.id.tvEmailUser);
        civFoto = header.findViewById(R.id.civPhotoUser);

        gruposViewModel = new ViewModelProvider(this).get(GruposViewModel.class);

        // Subida de foto de perfil deshabilitada temporalmente
        /*
        gruposViewModel.getPhotoUploadSuccess().observe(this, photoUrl -> {
            if (photoUrl != null && !photoUrl.isEmpty()) {
                Picasso.get().load(photoUrl).into(civFoto);
                Toast.makeText(this, "Se ha subido la imagen", Toast.LENGTH_SHORT).show();
            }
        });
        */

        gruposViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
            }
        });

        if (!isGuest && usuario != null) {
            if (Constantes.usuario == null || !usuario.getUid().equals(Constantes.usuario.getUid())) {
                Constantes.usuario = usuario;
            }

            tvNameUser.setText(usuario.getNombre());
            tvEmailUser.setText(usuario.getEmail());

            String foto = usuario.getFoto();
            if(foto != null && !foto.isEmpty()) Picasso.get().load(foto).into(civFoto);
            // Subida de foto de perfil deshabilitada temporalmente
            // civFoto.setOnClickListener(v -> foto());

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }

            gruposViewModel.getUsuarioLiveData().observe(this, u -> {
                if (u != null) {
                    usuario = u;
                    if (u.getNombre() != null && !u.getNombre().isEmpty()) {
                        tvNameUser.setText(u.getNombre());
                    }
                    if (u.getEmail() != null && !u.getEmail().isEmpty()) {
                        tvEmailUser.setText(u.getEmail());
                    }
                    String updatedFoto = u.getFoto();
                    if (updatedFoto != null && !updatedFoto.isEmpty()) {
                        Picasso.get().load(updatedFoto).into(civFoto);
                    }
                    suscribirAGruposUsuario(u);
                }
            });

            gruposViewModel.getIsAdminApp().observe(this, esAdminApp -> {
                if (navigationView == null) return;
                MenuItem secAdmin = navigationView.getMenu().findItem(R.id.nav_section_admin);
                if (secAdmin != null) {
                    secAdmin.setVisible(Boolean.TRUE.equals(esAdminApp));
                }
            });

            suscribirAGruposUsuario(usuario);
            if (usuario.getUid() != null && !usuario.getUid().isEmpty()) {
                gruposViewModel.startListeningUsuario(usuario.getUid());
                gruposViewModel.verificarAdminApp(usuario.getUid());
            }
        } else {
            GrupoActivoManager.clear(this);
            usuario = new Usuario();
            tvNameUser.setText("Invitado");
            tvEmailUser.setText("Modo público • Toca para iniciar sesión");
            header.setOnClickListener(v -> irALogin());
            civFoto.setOnClickListener(v -> irALogin());
        }

        if (savedInstanceState == null) {
            checkInAppReview();
        }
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
                if (isFinishing() || isDestroyed()) return;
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

    private void irALogin() {
        Intent i = new Intent(this, LoginActivity.class);
        startActivity(i);
        Transiciones.fade(this);
        finish();
    }

    private void suscribirAGruposUsuario(Usuario user) {
        if (user == null) return;
        if (user.getGrupos() != null) {
            for (String gUuid : user.getGrupos()) {
                GrupoActivoManager.suscribirAGrupo(this, gUuid);
            }
        }
        GrupoActivoManager.suscribirAGrupo(this, user.getGrupoActual());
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
            MenuHelper.toggleTheme(this);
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

    // Subida de foto de perfil deshabilitada temporalmente
    /*
    private void foto() {
        final PopupMenu popupMenu = new PopupMenu(new ContextThemeWrapper(MenuLateralActivity.this, R.style.CustomPopupMenuStyle), civFoto);
        popupMenu.getMenuInflater().inflate(R.menu.menu_foto, popupMenu.getMenu());
        popupMenu.setOnMenuItemClickListener(menuItem -> {
            int itemId = menuItem.getItemId();
            if (itemId == R.id.agregar_foto) {
                abrirGaleria();
                return true;
            } else if (itemId == R.id.tomar_foto) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED) {
                    abrirCamara();
                } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                }
                return true;
            }
            return false;
        });
        popupMenu.show();
    }

    private void subirImagen(Uri fileUri) {
        if (usuario != null && usuario.getUid() != null && fileUri != null) {
            gruposViewModel.uploadUserPhoto(usuario, fileUri);
        }
    }

    private void abrirCamara() {
        try {
            File cameraDir = new File(getCacheDir(), "camera");
            if (!cameraDir.exists() && !cameraDir.mkdirs()) {
                Toast.makeText(this, "No se pudo preparar la cámara", Toast.LENGTH_SHORT).show();
                return;
            }
            File photoFile = new File(cameraDir, "profile_" + System.currentTimeMillis() + ".jpg");
            pendingCameraPhotoUri = FileProvider.getUriForFile(
                    this,
                    getApplicationContext().getPackageName() + ".provider",
                    photoFile
            );
            takePictureLauncher.launch(pendingCameraPhotoUri);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir la cámara", Toast.LENGTH_SHORT).show();
        }
    }

    private void abrirGaleria() {
        pickPhotoLauncher.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }
    */
}