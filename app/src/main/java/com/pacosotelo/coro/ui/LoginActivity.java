package com.pacosotelo.coro.ui;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.SignInButton;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import androidx.lifecycle.ViewModelProvider;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.GoogleAuthProvider;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Usuario;
import com.pacosotelo.coro.tools.EdgeToEdgeHelper;
import com.pacosotelo.coro.tools.FavoritosManager;
import com.pacosotelo.coro.tools.Transiciones;
import com.pacosotelo.coro.viewmodel.AuthViewModel;

import java.util.Objects;

import com.pacosotelo.coro.databinding.ActivityLoginBinding;

// Clase que nos servirá para iniciar sesión;
public class LoginActivity extends AppCompatActivity {
    private ActivityLoginBinding binding;
    private static final String TAG_GOOGLE = "GoogleActivity";
    private GoogleSignInClient mGoogleSignInClient;
    private AuthViewModel authViewModel;

    private final ActivityResultLauncher<Intent> googleSignInLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result ->
                    procesarResultadoGoogle(result.getResultCode(), result.getData()));

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableAuto(this);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        EdgeToEdgeHelper.applyRootInsets(this, true);

        // Creamos nuestro GoogleSignInOptions para poder obtener el cliente
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(
                GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.default_web_client_id))
                .requestEmail()
                .build();

        // Obtenemos el cliente de google
        mGoogleSignInClient = GoogleSignIn.getClient(this, gso);

        // Inicializamos el ViewModel
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        // Observamos el estado de carga
        authViewModel.getIsLoading().observe(this, isLoading -> {
            boolean enabled = !Boolean.TRUE.equals(isLoading);
            binding.bIniciarSesion.setEnabled(enabled);
            binding.btngmail.setEnabled(enabled);
            binding.bEntrarSinCuenta.setEnabled(enabled);
        });

        // Observamos errores
        authViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                authViewModel.clearErrorMessage();
                new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                    .setTitle("Error de Autenticación")
                    .setMessage(error)
                    .setPositiveButton("Aceptar", null)
                    .show();
            }
        });

        // Observamos éxito en inicio de sesión
        authViewModel.getUserAuthenticated().observe(this, usuario -> {
            if (usuario != null) {
                FavoritosManager.migrateLocalFavoritesToUser(this, usuario.getUid());
                Toast.makeText(this, getString(R.string.bienvenida) + " " + usuario.getNombre(), Toast.LENGTH_SHORT).show();
                Intent i = new Intent(LoginActivity.this, MenuLateralActivity.class);
                i.putExtra("usuario", usuario);
                startActivity(i);
                Transiciones.fade(this);
                finish();
            }
        });

        // Observamos el estado de restablecer contraseña
        authViewModel.getPasswordResetStatus().observe(this, status -> {
            if (status != null && !status.isEmpty()) {
                authViewModel.clearPasswordResetStatus();
                Toast.makeText(this, status, Toast.LENGTH_SHORT).show();
            }
        });

        // Llamamos este metodo para cambiarle el texto Sign In a Google
        setGoogleButtonText(binding.btngmail, getString(R.string.google));

        // Si presionamos el boton inicar con google
        binding.btngmail.setOnClickListener(v -> iniciarConGoogle());

        // Si presionamos el boton de iniciar sesión
        binding.bIniciarSesion.setOnClickListener(v -> iniciarSesion());

        // Si presionamos el text de registrarse
        binding.tvRegistrate.setOnClickListener(v -> registrarse());

        // Entrar sin cuenta al modo público
        binding.bEntrarSinCuenta.setOnClickListener(v -> entrarComoInvitado());

        binding.tvResetear.setOnClickListener(v -> {
            MaterialAlertDialogBuilder alert = new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog);
            alert.setTitle("Resetear contraseña");

            View inputView = getLayoutInflater().inflate(R.layout.dialog_input_field, null);
            TextInputLayout inputLayout = inputView.findViewById(R.id.dialogInputLayout);
            TextInputEditText inputEditText = inputView.findViewById(R.id.dialogInputEditText);
            inputLayout.setHint("Ingresa tu correo electrónico");
            inputEditText.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);

            alert.setView(inputView);
            alert.setPositiveButton("Aceptar", (dialog, whichButton) -> {
                String correo = inputEditText.getText() != null ? inputEditText.getText().toString().trim() : "";

                if(TextUtils.isEmpty(correo)) {
                    Toast.makeText(LoginActivity.this, "Ingresa tu correo electrónico", Toast.LENGTH_SHORT).show();
                    return;
                }

                authViewModel.sendPasswordResetEmail(correo);
            });
            alert.setNegativeButton("Cancelar", null);

            alert.show();
        });
    }

    private void procesarResultadoGoogle(int resultCode, Intent data) {
        if (resultCode == RESULT_CANCELED && data == null) {
            return;
        }
        if (data == null) {
            Toast.makeText(this, "No se pudo iniciar sesión con Google. Intenta de nuevo.", Toast.LENGTH_SHORT).show();
            return;
        }

        Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
        try {
            GoogleSignInAccount account = task.getResult(ApiException.class);
            if (account != null && account.getIdToken() != null) {
                Log.d(TAG_GOOGLE, "firebaseAuthWithGoogle:" + account.getId());
                firebaseAuthWithGoogle(account.getIdToken());
            } else {
                Log.w(TAG_GOOGLE, "Google Sign-In sin ID Token (resultCode=" + resultCode + ")");
                Toast.makeText(this, "No se pudo completar el inicio de sesión con Google.", Toast.LENGTH_SHORT).show();
            }
        } catch (ApiException e) {
            int code = e.getStatusCode();
            if (code == 12501 || (code == 16 && resultCode == RESULT_CANCELED)) {
                return;
            }
            Log.w(TAG_GOOGLE, "Google sign in failed. Code: " + code, e);
            String mensaje = (code == 7)
                    ? "Revisa tu conexión a internet e intenta de nuevo."
                    : "No se pudo iniciar sesión con Google en este momento. Intenta de nuevo.";
            new MaterialAlertDialogBuilder(this, R.style.CustomMaterialDialog)
                    .setTitle("Error de Autenticación")
                    .setMessage(mensaje)
                    .setPositiveButton("Aceptar", null)
                    .show();
        }
    }

    // Metodo que autenticará la cuenta de google
    private void firebaseAuthWithGoogle(String idToken) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        authViewModel.signInWithCredential(credential);
    }

    // Metodo para iniciar sesión con google
    private void iniciarConGoogle() {
        Intent signInIntent = mGoogleSignInClient.getSignInIntent();
        googleSignInLauncher.launch(signInIntent);
    }

    // Metodo para iniciar sesión con correo y contraseña
    public void iniciarSesion(){
        // Obtenemos el correo y la contraseña de sus respectivos campos
        final String correo = Objects.requireNonNull(binding.etCorreo.getText()).toString().trim();
        final String pass = Objects.requireNonNull(binding.etPass.getText()).toString();

        // Si el correo está vacío
        if (TextUtils.isEmpty(correo)){
            // Le mandamos un aviso al usuario para que introduzca su correo
            Toast.makeText(LoginActivity.this, R.string.introduce_correo,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        // Si la contraseña está vacía
        if (TextUtils.isEmpty(pass)){
            // Le mandamos un aviso al usuario para que introduzca su contraseña
            Toast.makeText(LoginActivity.this, R.string.introduce_contrasena,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        // Verficamos que la contraseña sea mayor de 8 carácteres
        if(pass.length() < 8) {
            // Si no, mandamos un aviso al usuario
            Toast.makeText(LoginActivity.this, R.string.minimo_ocho_caracteres,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        //Autenticación de usuario mediante correo y contraseña
        authViewModel.signInWithEmail(correo, pass);
    }

    // Si el usuario decidió registrarse lo mandamos a esa activity
    public void registrarse(){
        Intent i = new Intent(LoginActivity.this, RegistrarseActivity.class);
        startActivity(i);
        Transiciones.left(this);
        finish();
    }

    private void entrarComoInvitado() {
        Intent i = new Intent(LoginActivity.this, MenuLateralActivity.class);
        i.putExtra("guest", true);
        startActivity(i);
        Transiciones.fade(this);
        finish();
    }



    // Metodo para cambiarle el texto Sign In a Google al boton de Google
    protected void setGoogleButtonText(SignInButton signInButton, String texto) {
        // Encontrar el texto que esta dentro del boton
        for (int i = 0; i < signInButton.getChildCount(); i++) {
            View v = signInButton.getChildAt(i);
            // Si es un text view
            if (v instanceof TextView) {
                TextView tv = (TextView) v;
                tv.setText(texto); // Le cambiamos el texto
                return;
            }
        }
    }
}