package com.example.project_final_cinema.ui.profile;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.model.Profile;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.ProfileApi;
import com.example.project_final_cinema.repository.AuthRepository;
import com.example.project_final_cinema.repository.ProfileRepository;
import com.example.project_final_cinema.session.SessionManager;
import java.util.List;
import java.util.Objects;
import retrofit2.Call;

public class ProfileViewModel extends ViewModel {
    private final ProfileRepository repository;

    private final MutableLiveData<Profile> profile = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> savingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<String> successMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> emptyState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> authExpired = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> isEditing = new MutableLiveData<>(false);

    private Call<List<Profile>> activeProfileCall;
    private Call<List<Profile>> activeUpdateCall;
    private boolean cleared;

    public ProfileViewModel(ProfileRepository repository) {
        this.repository = Objects.requireNonNull(repository, "ProfileRepository không được null.");
    }

    public LiveData<Profile> getProfile() { return profile; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<Boolean> getSavingState() { return savingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<String> getSuccessMessage() { return successMessage; }
    public LiveData<Boolean> getEmptyState() { return emptyState; }
    public LiveData<Boolean> getAuthExpired() { return authExpired; }
    public LiveData<Boolean> getIsEditing() { return isEditing; }

    public void setEditingMode(boolean editing) {
        if (Boolean.TRUE.equals(savingState.getValue())) return; // Do not allow changing edit mode while saving!
        isEditing.setValue(editing);
    }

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

        if (!Profile.isValidFullName(fullName)) {
            errorMessage.setValue("Họ và tên không được để trống và tối đa 120 ký tự.");
            return;
        }

        String normalizedPhone = Profile.normalizePhoneE164(phone);
        if (normalizedPhone != null && !Profile.isValidPhoneE164(normalizedPhone)) {
            errorMessage.setValue("Số điện thoại không đúng định dạng.");
            return;
        }

        cancelUpdateCall();
        savingState.setValue(true);
        errorMessage.setValue(null);
        successMessage.setValue(null);

        activeUpdateCall = repository.updateCurrentProfile(fullName, phone, result -> {
            if (cleared) return;
            savingState.setValue(false);
            if (result.isSuccess()) {
                Profile updatedServerProfile = result.getData();
                if (updatedServerProfile != null) {
                    profile.setValue(updatedServerProfile);
                } else {
                    requestProfile();
                }
                successMessage.setValue("Cập nhật thông tin cá nhân thành công.");
                isEditing.setValue(false);
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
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

        activeProfileCall = repository.getCurrentProfile(result -> {
            if (cleared) return;
            loadingState.setValue(false);
            if (result.isSuccess()) {
                Profile data = result.getData();
                if (data != null) {
                    profile.setValue(data);
                    emptyState.setValue(false);
                    errorMessage.setValue(null);
                } else {
                    profile.setValue(null);
                    emptyState.setValue(true);
                    errorMessage.setValue(null);
                }
            } else if (result.getHttpStatus() == 401) {
                profile.setValue(null);
                authExpired.setValue(true);
            } else if (result.getHttpStatus() == 403) {
                profile.setValue(null);
                errorMessage.setValue("Bạn không có quyền truy cập hồ sơ này.");
                emptyState.setValue(false);
            } else if (result.getHttpStatus() == 404) {
                profile.setValue(null);
                emptyState.setValue(true);
                errorMessage.setValue(null);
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
            AuthRepository authRepo = AuthRepository.getInstance(applicationContext);
            ProfileRepository repo = new ProfileRepository(ApiClient.createService(ProfileApi.class), session, authRepo);
            return modelClass.cast(new ProfileViewModel(repo));
        }
    }
}
