package com.example.project_final_cinema.ui.auth;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.project_final_cinema.repository.AuthRepository;

public final class LoginViewModel extends AndroidViewModel {
    private final AuthRepository repository;
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> authenticated = new MutableLiveData<>(false);
    private final MutableLiveData<String> logoutMessage = new MutableLiveData<>();
    private final MutableLiveData<String> noticeMessage = new MutableLiveData<>();
    private boolean restoreAttempted;
    private boolean cleared;

    public LoginViewModel(@NonNull Application application) {
        super(application);
        repository = AuthRepository.getInstance(application);
    }

    public LiveData<Boolean> getLoading() { return loading; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getAuthenticated() { return authenticated; }
    public LiveData<String> getLogoutMessage() { return logoutMessage; }
    public LiveData<String> getNoticeMessage() { return noticeMessage; }

    public void restoreSession() {
        if (restoreAttempted || Boolean.TRUE.equals(loading.getValue())) return;
        restoreAttempted = true;
        loading.setValue(true);
        repository.restoreSession(result -> {
            if (cleared) return;
            loading.setValue(false);
            if (result.isSuccess()) authenticated.setValue(Boolean.TRUE.equals(result.getData()));
            else errorMessage.setValue(result.getMessage());
        });
    }

    public void retryRestore() {
        restoreAttempted = false;
        errorMessage.setValue(null);
        restoreSession();
    }

    public void login(String email, String password) {
        if (Boolean.TRUE.equals(loading.getValue())) return;
        String error = AuthInputValidator.validateLogin(email, password);
        errorMessage.setValue(error);
        if (error != null) return;
        loading.setValue(true);
        repository.login(email, password, result -> {
            if (cleared) return;
            loading.setValue(false);
            if (result.isSuccess()) authenticated.setValue(Boolean.TRUE.equals(result.getData()));
            else errorMessage.setValue(result.getMessage());
        });
    }

    public void logout() {
        if (Boolean.TRUE.equals(loading.getValue())) return;
        loading.setValue(true);
        repository.logout(result -> {
            if (cleared) return;
            loading.setValue(false);
            authenticated.setValue(false);
            logoutMessage.setValue(result.getData());
        });
    }

    public void recoverPassword(String email) {
        if (Boolean.TRUE.equals(loading.getValue())) return;
        if (email == null || email.trim().isEmpty() || email.trim().length() > 254
                || !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            errorMessage.setValue("Vui lòng nhập email hợp lệ trước khi đặt lại mật khẩu.");
            return;
        }
        loading.setValue(true);
        errorMessage.setValue(null);
        repository.recoverPassword(email, result -> {
            if (cleared) return;
            loading.setValue(false);
            if (result.isSuccess()) noticeMessage.setValue(result.getData());
            else errorMessage.setValue(result.getMessage());
        });
    }

    public void consumeNotice() { noticeMessage.setValue(null); }

    public void consumeLogoutMessage() { logoutMessage.setValue(null); }

    @Override protected void onCleared() { cleared = true; }
}
