package com.example.project_final_cinema.ui.auth;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.project_final_cinema.repository.AuthRepository;

public final class RegisterViewModel extends AndroidViewModel {
    private final AuthRepository repository;
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    // null: not finished; true: authenticated; false: confirmation required.
    private final MutableLiveData<Boolean> registrationResult = new MutableLiveData<>();
    private boolean cleared;

    public RegisterViewModel(@NonNull Application application) {
        super(application);
        repository = AuthRepository.getInstance(application);
    }

    public LiveData<Boolean> getLoading() { return loading; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getRegistrationResult() { return registrationResult; }

    public void register(String fullName, String email, String password, String confirmation) {
        if (Boolean.TRUE.equals(loading.getValue())) return;
        String error = AuthInputValidator.validateRegistration(fullName, email, password, confirmation);
        errorMessage.setValue(error);
        if (error != null) return;
        loading.setValue(true);
        repository.register(fullName, email, password, result -> {
            if (cleared) return;
            loading.setValue(false);
            if (result.isSuccess()) registrationResult.setValue(result.getData());
            else errorMessage.setValue(result.getMessage());
        });
    }

    @Override protected void onCleared() { cleared = true; }
}
