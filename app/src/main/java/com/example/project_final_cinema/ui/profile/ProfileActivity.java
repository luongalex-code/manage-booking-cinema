package com.example.project_final_cinema.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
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
import com.example.project_final_cinema.model.Profile;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.auth.LoginViewModel;
import com.example.project_final_cinema.ui.home.HomeActivity;
import com.example.project_final_cinema.ui.tickets.MyTicketsActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class ProfileActivity extends AppCompatActivity {

    private ProfileViewModel profileViewModel;
    private LoginViewModel authViewModel;

    private View scrollProfile;
    private View personalInfoCard;
    private View overviewCard;
    private View progress;
    private View emptyView;
    private View errorContainer;
    private TextView errorText;
    private Button retryButton;

    private TextView tvDisplayName;
    private TextView tvHandle;
    private TextView tvToggleEdit;
    private TextView tvMembershipBadge;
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

        profileViewModel.loadProfile();
    }

    private void initViews() {
        scrollProfile = findViewById(R.id.scroll_profile);
        overviewCard = findViewById(R.id.ll_profile_overview_card);
        personalInfoCard = findViewById(R.id.ll_personal_info_card);

        progress = findViewById(R.id.progressProfile);
        emptyView = findViewById(R.id.tvProfileEmpty);
        errorContainer = findViewById(R.id.profileErrorContainer);
        errorText = findViewById(R.id.tvProfileError);
        retryButton = findViewById(R.id.btnRetryProfile);

        tvDisplayName = findViewById(R.id.tv_profile_display_name);
        tvHandle = findViewById(R.id.tv_profile_handle);
        tvToggleEdit = findViewById(R.id.tv_btn_toggle_edit);
        tvMembershipBadge = findViewById(R.id.tv_membership_badge);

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
        if (tvMembershipBadge != null) tvMembershipBadge.setVisibility(View.GONE);
    }

    private void setupListeners() {
        if (retryButton != null) {
            retryButton.setOnClickListener(v -> profileViewModel.retry());
        }

        if (tvToggleEdit != null) {
            tvToggleEdit.setOnClickListener(v -> {
                if (Boolean.TRUE.equals(profileViewModel.getSavingState().getValue())) return;
                if (isEditing) {
                    cancelEditing();
                } else {
                    profileViewModel.clearMessages();
                    profileViewModel.setEditingMode(true);
                }
            });
        }

        if (btnCancelEdit != null) {
            btnCancelEdit.setOnClickListener(v -> {
                if (Boolean.TRUE.equals(profileViewModel.getSavingState().getValue())) return;
                cancelEditing();
            });
        }

        if (btnSave != null) {
            btnSave.setOnClickListener(v -> {
                if (Boolean.TRUE.equals(profileViewModel.getSavingState().getValue())) return;
                String fullName = etFullName.getText().toString();
                String phone = etPhone.getText().toString();
                profileViewModel.updateProfile(fullName, phone);
            });
        }

        findViewById(R.id.btn_change_password).setOnClickListener(v ->
                new ChangePasswordDialog().show(getSupportFragmentManager(), "change_password"));

        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.auth_account_title)
                    .setMessage(R.string.auth_logout_confirm)
                    .setNegativeButton(R.string.auth_cancel, null)
                    .setPositiveButton(R.string.auth_logout, (dialog, which) -> authViewModel.logout())
                    .show());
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
                if (item.getItemId() == R.id.nav_tickets) {
                    startActivity(new Intent(this, MyTicketsActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                    finish();
                    return true;
                }
                return item.getItemId() == R.id.nav_profile;
            });
        }
    }

    private void cancelEditing() {
        profileViewModel.clearMessages();
        bindProfile(profileViewModel.getProfile().getValue());
        profileViewModel.setEditingMode(false);
    }

    private void observeViewModels() {
        profileViewModel.getProfile().observe(this, this::bindProfile);

        profileViewModel.getIsEditing().observe(this, this::applyEditMode);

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
            if (btnSave != null) {
                btnSave.setEnabled(!isSaving);
                btnSave.setText(isSaving ? "Đang lưu..." : getString(R.string.btn_save_changes));
            }
            if (btnCancelEdit != null) btnCancelEdit.setEnabled(!isSaving);
            if (tvToggleEdit != null) tvToggleEdit.setEnabled(!isSaving);
            if (etFullName != null) etFullName.setEnabled(!isSaving && isEditing);
            if (etPhone != null) etPhone.setEnabled(!isSaving && isEditing);
        });

        profileViewModel.getSuccessMessage().observe(this, msg -> {
            if (msg != null) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                profileViewModel.clearMessages();
            }
        });

        profileViewModel.getAuthExpired().observe(this, expired -> {
            if (Boolean.TRUE.equals(expired)) {
                Toast.makeText(this, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", Toast.LENGTH_LONG).show();
                openLogin();
            }
        });

        authViewModel.getLogoutMessage().observe(this, message -> {
            if (message == null) return;
            authViewModel.consumeLogoutMessage();
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, HomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });
    }

    private void bindProfile(Profile profile) {
        if (profile == null) return;

        String displayName = profile.getDisplayName();
        if (tvDisplayName != null) tvDisplayName.setText(displayName);

        String fullName = profile.getFullName();
        if (etFullName != null) etFullName.setText(fullName);

        String phoneDisplay = profile.getPhoneDisplay();
        if (etPhone != null) etPhone.setText(phoneDisplay);

        String email = profile.getEmail();
        if (email == null || email.trim().isEmpty()) {
            SessionManager session = SessionManager.getInstance(getApplicationContext());
            email = session.getUserEmail();
            if (email == null) email = "";
        }

        String handle = profile.getHandle();
        if (tvHandle != null) tvHandle.setText(!handle.isEmpty() ? handle : email);

        if (etEmail != null) etEmail.setText(email);
        if (etUsernameFixed != null) etUsernameFixed.setText(!handle.isEmpty() ? handle : email);
    }

    private void applyEditMode(boolean edit) {
        this.isEditing = edit;
        boolean isSaving = Boolean.TRUE.equals(profileViewModel.getSavingState().getValue());

        if (etFullName != null) etFullName.setEnabled(edit && !isSaving);
        if (etPhone != null) etPhone.setEnabled(edit && !isSaving);

        if (btnSave != null) btnSave.setVisibility(edit ? View.VISIBLE : View.GONE);
        if (btnCancelEdit != null) btnCancelEdit.setVisibility(edit ? View.VISIBLE : View.GONE);
        if (tvToggleEdit != null) tvToggleEdit.setText(edit ? "Đóng" : "Chỉnh sửa");

        if (edit && !isSaving && etFullName != null) {
            etFullName.requestFocus();
            if (etFullName.getText() != null) {
                etFullName.setSelection(etFullName.getText().length());
            }
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(etFullName, InputMethodManager.SHOW_IMPLICIT);
            }
        }

        renderState();
    }

    private void renderState() {
        boolean loading = Boolean.TRUE.equals(profileViewModel.getLoadingState().getValue());
        boolean empty = Boolean.TRUE.equals(profileViewModel.getEmptyState().getValue());
        String error = profileViewModel.getErrorMessage().getValue();

        // P06: Scroll container and btnLogout must ALWAYS remain accessible!
        if (scrollProfile != null) scrollProfile.setVisibility(View.VISIBLE);

        progress.setVisibility(loading ? View.VISIBLE : View.GONE);

        boolean showError = !loading && error != null && !empty && !isEditing;
        errorContainer.setVisibility(showError ? View.VISIBLE : View.GONE);
        if (showError) {
            errorText.setText(error);
        }

        boolean showEmpty = !loading && error == null && empty;
        emptyView.setVisibility(showEmpty ? View.VISIBLE : View.GONE);

        boolean showCards = !loading && !empty && profileViewModel.getProfile().getValue() != null && (!showError || isEditing);
        if (overviewCard != null) overviewCard.setVisibility(showCards ? View.VISIBLE : View.GONE);
        if (personalInfoCard != null) personalInfoCard.setVisibility(showCards ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        requireLogin();
    }

    private boolean requireLogin() {
        SessionManager session = SessionManager.getInstance(getApplicationContext());
        if (!session.hasSession()) {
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
