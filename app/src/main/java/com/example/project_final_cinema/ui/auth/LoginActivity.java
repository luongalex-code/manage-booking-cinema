package com.example.project_final_cinema.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.repository.ProfileRepository;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.admin.AdminDashboardActivity;
import com.example.project_final_cinema.ui.home.HomeActivity;

public class LoginActivity extends AppCompatActivity {
    public static final String EXTRA_CONFIRM_EMAIL = "confirm_email";
    private LoginViewModel viewModel;
    private EditText email;
    private EditText password;
    private boolean navigating;
    private final ActivityResultLauncher<Intent> registerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK) return;
                Intent data = result.getData();
                if (data != null && data.getBooleanExtra(EXTRA_CONFIRM_EMAIL, false)) {
                    getIntent().putExtra(EXTRA_CONFIRM_EMAIL, true);
                    renderState();
                } else {
                    openHome();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null && savedInstanceState.getBoolean(EXTRA_CONFIRM_EMAIL)) {
            getIntent().putExtra(EXTRA_CONFIRM_EMAIL, true);
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.loginRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        email = findViewById(R.id.etUsername);
        password = findViewById(R.id.etPassword);
        findViewById(R.id.iv_toggle_password).setOnClickListener(view -> {
            boolean hidden = password.getTransformationMethod()
                    instanceof android.text.method.PasswordTransformationMethod;
            password.setTransformationMethod(hidden ? null
                    : android.text.method.PasswordTransformationMethod.getInstance());
            ((android.widget.ImageView) view).setImageResource(hidden ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            view.setContentDescription(getString(hidden ? R.string.auth_hide_password : R.string.auth_show_password));
            password.setSelection(password.length());
        });
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);
        viewModel = new ViewModelProvider(this).get(LoginViewModel.class);
        findViewById(R.id.btnLogin).setOnClickListener(view -> submitLogin());
        findViewById(R.id.tvForgotPassword).setOnClickListener(view ->
                viewModel.recoverPassword(email.getText().toString()));
        password.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_DONE) return false;
            submitLogin();
            return true;
        });
        findViewById(R.id.btnRestoreSession).setOnClickListener(view -> viewModel.retryRestore());
        findViewById(R.id.tvRegisterLink).setOnClickListener(view -> {
            Intent register = new Intent(this, RegisterActivity.class);
            if (isBookingLogin()) registerLauncher.launch(register);
            else startActivity(register);
        });
        findViewById(R.id.btnContinueAsGuest).setOnClickListener(view -> openGuestHome());
        viewModel.getLoading().observe(this, ignored -> renderState());
        viewModel.getErrorMessage().observe(this, ignored -> renderState());
        viewModel.getAuthenticated().observe(this, authenticated -> {
            if (Boolean.TRUE.equals(authenticated)) openHome();
        });
        viewModel.getNoticeMessage().observe(this, message -> {
            if (message == null) return;
            viewModel.consumeNotice();
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.auth_recovery_title)
                    .setMessage(message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        });
        renderState();
        viewModel.restoreSession();
    }

    private void submitLogin() {
        viewModel.login(email.getText().toString(), password.getText().toString());
    }

    private void renderState() {
        boolean loading = Boolean.TRUE.equals(viewModel.getLoading().getValue());
        email.setEnabled(!loading);
        password.setEnabled(!loading);
        findViewById(R.id.btnLogin).setEnabled(!loading);
        findViewById(R.id.tvRegisterLink).setEnabled(!loading);
        findViewById(R.id.tvForgotPassword).setEnabled(!loading);
        findViewById(R.id.progressLogin).setVisibility(loading ? View.VISIBLE : View.GONE);
        String message = viewModel.getErrorMessage().getValue();
        if (message == null && getIntent().getBooleanExtra(EXTRA_CONFIRM_EMAIL, false)) {
            message = getString(R.string.auth_verify_email);
        }
        findViewById(R.id.llValidationBox).setVisibility(message == null ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.tvValidationText)).setText(message);
        SessionManager session = SessionManager.getInstance(getApplicationContext());
        findViewById(R.id.btnRestoreSession).setVisibility(!loading
                && (session.getRefreshToken() != null || session.getAccessToken() != null)
                ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnContinueAsGuest).setVisibility(!loading
                && !isBookingLogin() && !session.hasSession() ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(EXTRA_CONFIRM_EMAIL, getIntent().getBooleanExtra(EXTRA_CONFIRM_EMAIL, false));
    }

    private boolean isBookingLogin() {
        // Màn chọn suất mở Login để nhận lại kết quả. Các màn còn lại mở Login bình thường.
        return getPackageName().equals(getCallingPackage());
    }

    private void openGuestHome() {
        startActivity(new Intent(this, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private void openHome() {
        if (navigating) return;
        navigating = true;
        password.setText("");
        ProfileRepository.getInstance(this).fetchCurrentUserRole(result -> {
            if (isFinishing() || isDestroyed()) return;
            boolean admin = result.isSuccess() && "ADMIN".equalsIgnoreCase(result.getData());
            if (isBookingLogin() && !admin) {
                setResult(RESULT_OK);
                finish();
                return;
            }
            Class<?> destination = admin ? AdminDashboardActivity.class : HomeActivity.class;
            startActivity(new Intent(this, destination)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });
    }
}
