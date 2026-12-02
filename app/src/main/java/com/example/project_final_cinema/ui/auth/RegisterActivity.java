package com.example.project_final_cinema.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.ui.home.HomeActivity;

public class RegisterActivity extends AppCompatActivity {
    private RegisterViewModel viewModel;
    private EditText fullName;
    private EditText email;
    private EditText password;
    private EditText confirmation;
    private boolean navigating;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_register);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.registerRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        fullName = findViewById(R.id.etFullName);
        email = findViewById(R.id.etUsername);
        password = findViewById(R.id.etPassword);
        confirmation = findViewById(R.id.etConfirmPassword);
        configurePasswordToggle(password, R.id.iv_toggle_register_password);
        configurePasswordToggle(confirmation, R.id.iv_toggle_confirm_password);
        confirmation.setImeOptions(EditorInfo.IME_ACTION_DONE);
        viewModel = new ViewModelProvider(this).get(RegisterViewModel.class);
        findViewById(R.id.btnRegister).setOnClickListener(view -> submitRegistration());
        confirmation.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_DONE) return false;
            submitRegistration();
            return true;
        });
        findViewById(R.id.tvLoginLink).setOnClickListener(view -> finish());
        findViewById(R.id.btnBack).setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (!Boolean.TRUE.equals(viewModel.getLoading().getValue())) finish();
            }
        });
        viewModel.getLoading().observe(this, ignored -> renderState());
        viewModel.getErrorMessage().observe(this, ignored -> renderState());
        viewModel.getRegistrationResult().observe(this, authenticated -> {
            if (authenticated != null) finishRegistration(authenticated);
        });
    }

    private void submitRegistration() {
        viewModel.register(fullName.getText().toString(), email.getText().toString(),
                password.getText().toString(), confirmation.getText().toString());
    }

    private void configurePasswordToggle(EditText input, int toggleId) {
        findViewById(toggleId).setOnClickListener(view -> {
            boolean hidden = input.getTransformationMethod()
                    instanceof android.text.method.PasswordTransformationMethod;
            input.setTransformationMethod(hidden ? null
                    : android.text.method.PasswordTransformationMethod.getInstance());
            ((android.widget.ImageView) view).setImageResource(hidden ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            view.setContentDescription(getString(hidden ? R.string.auth_hide_password : R.string.auth_show_password));
            input.setSelection(input.length());
        });
    }

    private void renderState() {
        boolean loading = Boolean.TRUE.equals(viewModel.getLoading().getValue());
        fullName.setEnabled(!loading);
        email.setEnabled(!loading);
        password.setEnabled(!loading);
        confirmation.setEnabled(!loading);
        findViewById(R.id.btnRegister).setEnabled(!loading);
        findViewById(R.id.tvLoginLink).setEnabled(!loading);
        findViewById(R.id.btnBack).setEnabled(!loading);
        findViewById(R.id.progressRegister).setVisibility(loading ? View.VISIBLE : View.GONE);
        String error = viewModel.getErrorMessage().getValue();
        findViewById(R.id.llValidationBanner).setVisibility(error == null ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.tvErrorBannerText)).setText(error);
    }

    private void finishRegistration(boolean authenticated) {
        if (navigating) return;
        navigating = true;
        password.setText("");
        confirmation.setText("");
        if (getCallingActivity() != null) {
            setResult(RESULT_OK, new Intent().putExtra(LoginActivity.EXTRA_CONFIRM_EMAIL, !authenticated));
            finish();
            return;
        }
        Intent intent = authenticated ? new Intent(this, HomeActivity.class)
                : new Intent(this, LoginActivity.class).putExtra(LoginActivity.EXTRA_CONFIRM_EMAIL, true);
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
