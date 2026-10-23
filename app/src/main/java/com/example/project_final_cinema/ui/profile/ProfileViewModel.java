package com.example.project_final_cinema.ui.profile;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.model.UserProfile;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.ProfileApi;
import com.example.project_final_cinema.repository.ProfileRepository;
import com.example.project_final_cinema.session.SessionManager;
import java.util.List;
import java.util.Objects;
import retrofit2.Call;

public class ProfileViewModel extends ViewModel {
    private final ProfileRepository repository;

    private final MutableLiveData<UserProfile> profile = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> savingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<String> successMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> emptyState = new MutableLiveData<>(false);

    private Call<List<UserProfile>> activeProfileCall;
    private Call<Void> activeUpdateCall;
    private boolean cleared;

    public ProfileViewModel(ProfileRepository repository) {
        this.repository = Objects.requireNonNull(repository, "ProfileRepository không được null.");
    }

    public LiveData<UserProfile> getProfile() { return profile; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<Boolean> getSavingState() { return savingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<String> getSuccessMessage() { return successMessage; }
    public LiveData<Boolean> getEmptyState() { return emptyState; }

    public void loadProfile() {
        if (cleared) return;
        if (profile.getValue() != null || Boolean.TRUE.equals(loadingState.getValue())) return;
        requestProfile();
    }

    public void retry() {
        if (!cleared) {
            requestProfile();
        }
    }

    public void updateProfile(String fullName, String phone) {
        if (cleared || Boolean.TRUE.equals(savingState.getValue())) return;

        if (fullName == null || fullName.trim().isEmpty()) {
            errorMessage.setValue("Họ và tên không được để trống.");
            return;
        }
        if (fullName.trim().length() > 120) {
            errorMessage.setValue("Họ và tên không được quá 120 ký tự.");
            return;
        }

        cancelUpdateCall();
        savingState.setValue(true);
        errorMessage.setValue(null);
        successMessage.setValue(null);

        activeUpdateCall = repository.updateProfile(fullName, phone, result -> {
            if (cleared) return;
            savingState.setValue(false);
            if (result.isSuccess()) {
                UserProfile current = profile.getValue();
                if (current != null) {
                    current.setFullName(fullName.trim());
                    if (phone != null) current.setPhoneE164(phone.trim());
                    profile.setValue(current);
                } else {
                    requestProfile();
                }
                successMessage.setValue("Cập nhật thông tin cá nhân thành công.");
            } else {
                errorMessage.setValue(result.getMessage());
            }
        });
    }

    public void clearMessages() {
        errorMessage.setValue(null);
        successMessage.setValue(null);
    }

    private void requestProfile() {
        cancelProfileCall();
        loadingState.setValue(true);
        errorMessage.setValue(null);
        emptyState.setValue(false);

        activeProfileCall = repository.getProfile(result -> {
            if (cleared) return;
            loadingState.setValue(false);
            if (result.isSuccess()) {
                UserProfile data = result.getData();
                if (data != null) {
                    profile.setValue(data);
                    emptyState.setValue(false);
                } else {
                    profile.setValue(null);
                    emptyState.setValue(true);
                }
            } else if (result.getHttpStatus() == 404) {
                profile.setValue(null);
                emptyState.setValue(true);
            } else {
                profile.setValue(null);
                errorMessage.setValue(result.getMessage());
                emptyState.setValue(false);
            }
        });
    }

    private void cancelProfileCall() {
        if (activeProfileCall != null) {
            activeProfileCall.cancel();
            activeProfileCall = null;
        }
    }

    private void cancelUpdateCall() {
        if (activeUpdateCall != null) {
            activeUpdateCall.cancel();
            activeUpdateCall = null;
        }
    }

    @Override
    protected void onCleared() {
        cleared = true;
        cancelProfileCall();
        cancelUpdateCall();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context applicationContext;

        public Factory(Context context) {
            applicationContext = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass != ProfileViewModel.class) {
                throw new IllegalArgumentException("Unsupported ViewModel");
            }
            ApiClient.initialize(applicationContext);
            SessionManager session = SessionManager.getInstance(applicationContext);
            ProfileRepository repo = new ProfileRepository(ApiClient.createService(ProfileApi.class), session);
            return modelClass.cast(new ProfileViewModel(repo));
        }
    }
}
