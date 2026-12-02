package com.example.project_final_cinema.ui.profile;

import android.app.Application;
import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.repository.AuthRepository;
import com.example.project_final_cinema.ui.auth.AuthInputValidator;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class ChangePasswordDialog extends DialogFragment {
    @NonNull
    @Override public Dialog onCreateDialog(Bundle savedInstanceState) {
        PasswordViewModel viewModel = new ViewModelProvider(this).get(PasswordViewModel.class);
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        View form = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_change_password, null);
        EditText currentPassword = form.findViewById(R.id.et_current_password);
        EditText newPassword = form.findViewById(R.id.et_new_password);
        EditText confirmation = form.findViewById(R.id.et_confirm_new_password);
        TextView error = form.findViewById(R.id.tv_change_password_error);
        AlertDialog dialog = builder
                .setTitle(R.string.auth_change_password)
                .setView(form)
                .setNegativeButton(R.string.auth_cancel, null)
                .setPositiveButton(R.string.auth_update_password, null)
                .create();

        Runnable renderLoading = () -> {
            boolean loading = Boolean.TRUE.equals(viewModel.loading.getValue());
            setCancelable(!loading);
            currentPassword.setEnabled(!loading);
            newPassword.setEnabled(!loading);
            confirmation.setEnabled(!loading);
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(!loading);
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(!loading);
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setText(
                    loading ? R.string.auth_updating_password : R.string.auth_update_password);
        };
        dialog.setOnShowListener(ignored -> {
            renderLoading.run();
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
                String current = currentPassword.getText().toString();
                String password = newPassword.getText().toString();
                String validation = AuthInputValidator.validatePasswordChange(
                        current, password, confirmation.getText().toString());
                showError(error, validation);
                if (validation == null) viewModel.update(current, password);
            });
        });
        viewModel.loading.observe(this, ignored -> {
            if (dialog.isShowing()) renderLoading.run();
        });
        viewModel.result.observe(this, result -> {
            if (result == null) return;
            if (result.isSuccess()) {
                currentPassword.setText("");
                newPassword.setText("");
                confirmation.setText("");
                Toast.makeText(requireContext(), R.string.auth_password_updated, Toast.LENGTH_LONG).show();
                dismiss();
            } else {
                showError(error, result.getMessage());
            }
        });
        return dialog;
    }

    private void showError(TextView view, String message) {
        view.setText(message);
        view.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    public static final class PasswordViewModel extends AndroidViewModel {
        private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
        private final MutableLiveData<ApiResult<Boolean>> result = new MutableLiveData<>();

        public PasswordViewModel(@NonNull Application application) { super(application); }

        void update(String current, String password) {
            if (Boolean.TRUE.equals(loading.getValue())) return;
            result.setValue(null);
            loading.setValue(true);
            AuthRepository.getInstance(getApplication()).changePassword(current, password, response -> {
                loading.setValue(false);
                result.setValue(response);
            });
        }
    }
}
