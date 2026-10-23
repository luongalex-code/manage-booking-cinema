package com.example.project_final_cinema.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.UserProfile;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.auth.LoginViewModel;
import com.example.project_final_cinema.ui.home.HomeActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class ProfileActivity extends AppCompatActivity {

    private ProfileViewModel profileViewModel;
    private LoginViewModel authViewModel;

    private View scrollProfile;
    private View progress;
    private View emptyView;
    private View errorContainer;
    private TextView errorText;
    private Button retryButton;

    private TextView tvDisplayName;
    private TextView tvHandle;
    private TextView tvToggleEdit;
    private EditText etFullName;
    private EditText etUsernameFixed;
    private EditText etPhone;
    private EditText etEmail;
    private Button btnSave;
    private Button btnCancelEdit;
    private Button btnLogout;
    private BottomNavigationView bottomNavigation;

    private boolean isEditing = false;
    private boolean leavingForLogin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (requireLogin()) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_profile);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.profileRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        initViews();
        setupListeners();

        profileViewModel = new ViewModelProvider(this, new ProfileViewModel.Factory(getApplicationContext()))
                .get(ProfileViewModel.class);

        authViewModel = new ViewModelProvider(this).get(LoginViewModel.class);

        observeViewModels();

        setEditMode(false);
        profileViewModel.loadProfile();
    }

    private void initViews() {
        scrollProfile = findViewById(R.id.scroll_profile);
        progress = findViewById(R.id.progressProfile);
        emptyView = findViewById(R.id.tvProfileEmpty);
        errorContainer = findViewById(R.id.profileErrorContainer);
        errorText = findViewById(R.id.tvProfileError);
        retryButton = findViewById(R.id.btnRetryProfile);

        tvDisplayName = findViewById(R.id.tv_profile_display_name);
        tvHandle = findViewById(R.id.tv_profile_handle);
        tvToggleEdit = findViewById(R.id.tv_btn_toggle_edit);
        etFullName = findViewById(R.id.et_profile_fullname);
        etUsernameFixed = findViewById(R.id.et_profile_username_fixed);
        etPhone = findViewById(R.id.et_profile_phone);
        etEmail = findViewById(R.id.et_profile_email);
        btnSave = findViewById(R.id.btn_save_profile);
        btnCancelEdit = findViewById(R.id.btn_cancel_profile_edit);
        btnLogout = findViewById(R.id.btn_logout);
        bottomNavigation = findViewById(R.id.bottom_navigation_profile);

        if (etUsernameFixed != null) etUsernameFixed.setEnabled(false);
        if (etEmail != null) etEmail.setEnabled(false);
    }

    private void setupListeners() {
        if (retryButton != null) {
            retryButton.setOnClickListener(v -> profileViewModel.retry());
        }

        if (tvToggleEdit != null) {
            tvToggleEdit.setOnClickListener(v -> setEditMode(!isEditing));
        }

        if (btnCancelEdit != null) {
            btnCancelEdit.setOnClickListener(v -> {
                bindProfile(profileViewModel.getProfile().getValue());
                setEditMode(false);
            });
        }

        if (btnSave != null) {
            btnSave.setOnClickListener(v -> {
                String fullName = etFullName.getText().toString();
                String phone = etPhone.getText().toString();
                profileViewModel.updateProfile(fullName, phone);
            });
        }

        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.auth_account_title)
                        .setMessage(R.string.auth_logout_confirm)
                        .setNegativeButton(R.string.auth_cancel, null)
                        .setPositiveButton(R.string.auth_logout, (dialog, which) -> authViewModel.logout())
                        .show();
            });
        }

        if (bottomNavigation != null) {
            bottomNavigation.setSelectedItemId(R.id.nav_profile);
            bottomNavigation.setOnItemSelectedListener(item -> {
                if (item.getItemId() == R.id.nav_home) {
                    startActivity(new Intent(this, HomeActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                    finish();
                    return true;
                }
                return item.getItemId() == R.id.nav_profile;
            });
        }
    }

    private void observeViewModels() {
        profileViewModel.getProfile().observe(this, this::bindProfile);

        profileViewModel.getLoadingState().observe(this, ignored -> renderState());
        profileViewModel.getErrorMessage().observe(this, error -> {
            renderState();
            if (error != null && isEditing) {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            }
        });
        profileViewModel.getEmptyState().observe(this, ignored -> renderState());

        profileViewModel.getSavingState().observe(this, saving -> {
            boolean isSaving = Boolean.TRUE.equals(saving);
            if (btnSave != null) btnSave.setEnabled(!isSaving);
            if (btnCancelEdit != null) btnCancelEdit.setEnabled(!isSaving);
            if (etFullName != null) etFullName.setEnabled(!isSaving && isEditing);
            if (etPhone != null) etPhone.setEnabled(!isSaving && isEditing);
        });

        profileViewModel.getSuccessMessage().observe(this, msg -> {
            if (msg != null) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                profileViewModel.clearMessages();
                setEditMode(false);
            }
        });

        authViewModel.getLogoutMessage().observe(this, message -> {
            if (message == null) return;
            authViewModel.consumeLogoutMessage();
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            openLogin();
        });
    }

    private void bindProfile(UserProfile profile) {
        if (profile == null) return;

        String name = profile.getFullName();
        if (name == null || name.trim().isEmpty()) name = "Người dùng CineApp";

        if (tvDisplayName != null) tvDisplayName.setText(name);
        if (etFullName != null) etFullName.setText(name);

        String phone = profile.getPhoneE164();
        if (etPhone != null) etPhone.setText(phone != null ? phone : "");

        String email = profile.getEmail();
        if (email == null || email.trim().isEmpty()) {
            SessionManager session = SessionManager.getInstance(getApplicationContext());
            email = session.getAccessToken() != null ? "Tài khoản cá nhân" : "";
        }
        if (tvHandle != null) tvHandle.setText(email);
        if (etEmail != null) etEmail.setText(email);
        if (etUsernameFixed != null) etUsernameFixed.setText(email);
    }

    private void setEditMode(boolean edit) {
        this.isEditing = edit;
        if (etFullName != null) etFullName.setEnabled(edit);
        if (etPhone != null) etPhone.setEnabled(edit);

        if (btnSave != null) btnSave.setVisibility(edit ? View.VISIBLE : View.GONE);
        if (btnCancelEdit != null) btnCancelEdit.setVisibility(edit ? View.VISIBLE : View.GONE);
        if (tvToggleEdit != null) tvToggleEdit.setText(edit ? "Hủy" : getString(R.string.action_edit));
    }

    private void renderState() {
        boolean loading = Boolean.TRUE.equals(profileViewModel.getLoadingState().getValue());
        boolean empty = Boolean.TRUE.equals(profileViewModel.getEmptyState().getValue());
        String error = profileViewModel.getErrorMessage().getValue();

        progress.setVisibility(loading ? View.VISIBLE : View.GONE);

        boolean showError = !loading && error != null && !empty && !isEditing;
        errorContainer.setVisibility(showError ? View.VISIBLE : View.GONE);
        if (showError) {
            errorText.setText(error);
        }

        boolean showEmpty = !loading && error == null && empty;
        emptyView.setVisibility(showEmpty ? View.VISIBLE : View.GONE);

        boolean showContent = !loading && (error == null || isEditing) && !empty;
        scrollProfile.setVisibility(showContent ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        requireLogin();
    }

    private boolean requireLogin() {
        SessionManager session = SessionManager.getInstance(getApplicationContext());
        if (session.getAccessToken() == null) {
            openLogin();
            return true;
        }
        return false;
    }

    private void openLogin() {
        if (leavingForLogin) return;
        leavingForLogin = true;
        startActivity(new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
